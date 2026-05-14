package com.nbc.ubd.caf.core.jobs.rsg;

import com.day.cq.commons.Externalizer;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.replication.ReplicationActionType;
import com.day.cq.replication.ReplicationException;
import com.day.cq.replication.ReplicationOptions;
import com.day.cq.replication.Replicator;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.SftpException;
import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.config.RSGJobSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.RSG.*;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.jackrabbit.commons.JcrUtils;
import org.apache.jackrabbit.oak.spi.security.user.UserConstants;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.consumer.JobExecutionContext;
import org.apache.sling.event.jobs.consumer.JobExecutionResult;
import org.apache.sling.event.jobs.consumer.JobExecutor;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.zip.GZIPOutputStream;

@Component(service = JobExecutor.class,
        immediate = true, name="CAFRSGOrchestrationJobExecutor",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF RSG Primary Job Executor",
                JobExecutor.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC})
public class RSGOrchestrationJobExecutor implements JobExecutor {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient RSGJobSettingsConfig config;

    @Reference
    private transient JobManager jobManager;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Reference
    private transient Externalizer externalizer;

    @Reference
    private transient Replicator replicator;

    private ReplicationOptions replicationOptions;

    public JobExecutionResult process(final Job job, JobExecutionContext context) {
        // AEM aaCS best practices require node changes that are not in /home/users to be done from author and replicated forward
        if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

            logger.info(CAFConstants.LOG_PREFIX_STARTED + "RSG Orchestration Job started");

            if (!config.getRsgEnabled().equalsIgnoreCase("true")) {
                String msg = CAFConstants.LOG_PREFIX_FAILED + "Job is not enabled in config, not set to true. Canceling job.";
                logger.info(msg);
                context.log(msg);
                return context.result().message(msg).cancelled();
            }

            String strDoJobs = job.getProperty(CAFConstants.QSTRING_DO_JOBS, String.class);
            String strIsolatedContractNumbers = job.getProperty(CAFConstants.QSTRING_CONTRACT_NUMBERS, String.class);
            String strDoCompanyCugAdds = job.getProperty(CAFConstants.QSTRING_RSG_DO_COMPANY_CUG_ADDS, String.class);
            String strDoPositiveJobs = job.getProperty(CAFConstants.QSTRING_RSG_DO_POSITIVE_JOB, String.class);
            String strDoNegativeJobs = job.getProperty(CAFConstants.QSTRING_RSG_DO_NEGATIVE_JOB, String.class);
            String strDoInactivateJobs = job.getProperty(CAFConstants.QSTRING_RSG_DO_INACTIVATE_JOB, String.class);
            String strDoReplicateGroups = job.getProperty(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, String.class);

            List<RSGCompany> licenseeList;
            List<RSGProperty> propertiesList;
            List<RSGPGR> pgrList;
            List<RSGDLDICO> dldicoList;
            List<RSGTerritory> territoriesList;
            List<RSGCategory> categoriesList;
            List<RSGChannel> channelsList;
            List<RSGDealMaker> dealMakerList;

            List<RSGContract> enrichedContracts = Collections.synchronizedList(new ArrayList<>());

            long sftpStartTime = System.currentTimeMillis();

            boolean doJobs = StringUtils.isEmpty(strDoJobs) || strDoJobs.equalsIgnoreCase("true");
            boolean doCompanyCUGAdds = doJobs && (StringUtils.isEmpty(strDoCompanyCugAdds) || strDoCompanyCugAdds.equalsIgnoreCase("true"));
            boolean doPositiveJobs = doJobs && (StringUtils.isEmpty(strDoPositiveJobs) || strDoPositiveJobs.equalsIgnoreCase("true"));
            boolean doNegativeJobs = doJobs && (StringUtils.isEmpty(strDoNegativeJobs) || strDoNegativeJobs.equalsIgnoreCase("true"));
            boolean doInactivateJobs = doJobs && (StringUtils.isEmpty(strDoInactivateJobs) || strDoInactivateJobs.equalsIgnoreCase("true"));
            boolean doReplicateGroups = doJobs && config.isDoReplication() && (StringUtils.isEmpty(strDoReplicateGroups) || strDoReplicateGroups.equalsIgnoreCase("true"));

            try {
                context.initProgress(5, -1);
                context.log("Job initialized");

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "connecting to RSG SFTP server");

                ChannelSftp channelSftp = getChannelSFTP();

                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "connected to RSG SFTP server");

                /* Licensee Companies csv */
                licenseeList = createLicenseesList(CAFConstants.CSV_FILENAME_LICENSEE_COMPANIES, channelSftp, RSGCompany.rsgCompanyType.Licensee);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} licensee records", licenseeList.size());

                /* Property.csv */
                propertiesList = createPropertiesList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} property records", propertiesList.size());

                /* ProductGroupRights.csv */
                pgrList = createFullPGRList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} pgr records", pgrList.size());

                /* Dldico.csv */
                dldicoList = createDldicoList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} dldico records", dldicoList.size());

                /* Territory.csv */
                territoriesList = createTerritoryList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} territory records", territoriesList.size());

                /* STNCategory.csv */
                categoriesList = createCategoryList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} category records", categoriesList.size());

                /* SalesChannel.csv */
                channelsList = createChannelList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} channel records", channelsList.size());

                /* DealMaker.csv */
                dealMakerList = createDealMakerList(channelSftp);
                logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} deal maker records", dealMakerList.size());

                // close connection
                channelSftp.disconnect();
                channelSftp.getSession().disconnect();

            } catch (SftpException | JSchException | IOException e) {
                String msg = CAFConstants.LOG_PREFIX_ERROR + "RSG processing error";
                logger.error(msg, e);
                context.log(msg);
                return context.result().message(msg).cancelled();
            }

            long sftpEstimatedTime = System.currentTimeMillis() - sftpStartTime;
            logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "completed sftp files retrieval and prelim parsing in {} milliseconds", sftpEstimatedTime);

            context.incrementProgressCount(1);
            context.log("all objects created from SFTP files.");

            long positiveStartTime = System.currentTimeMillis();

            // isolated contract numbers can be sent directly to RSG servlet for manual / ad hoc / individual / selective bulk processing
            String[] isolatedContractNumbers = null;
            if (null != strIsolatedContractNumbers) {
                isolatedContractNumbers = strIsolatedContractNumbers.split(CAFConstants.COMMA);
            }

            // put all valid, in term contracts into a map with a list
            ConcurrentHashMap<String, ConcurrentHashMap<String, RSGInTermMapping>> pToC_map = new ConcurrentHashMap<>();

            logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "compiling in-term property mappings");

            boolean isIsolatedContracts = false;

            long numIntermPtoC = 0;
            long numUniqueIntermPtoC = 0;

            HashSet<String> uniqueInTermCompanies = new HashSet<>();

            replicationOptions = new ReplicationOptions();
            replicationOptions.setSynchronous(false);

            try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

                UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
                if (null != userManager) {

                    // create maps, for speed
                    Map<String, RSGCompany> companyMap = licenseeList.stream()
                            .collect(Collectors.toMap(
                                    RSGCompany::getCompanyCode,
                                    company -> company,
                                    (a, b) -> a   // merge function in case of duplicates
                            ));

                    Map<String, RSGDLDICO> dldicoMap = dldicoList.stream()
                            .collect(Collectors.toMap(
                                    RSGDLDICO::getCpo,
                                    dldico -> dldico,
                                    (a, b) -> a
                            ));

                    Map<String, RSGProperty> propertiesMap = propertiesList.stream()
                            .collect(Collectors.toMap(
                                    RSGProperty::getPropertyId,
                                    property -> property,
                                    (a, b) -> a
                            ));

                    Map<String, RSGTerritory> territoriesMap = territoriesList.stream()
                            .collect(Collectors.toMap(
                                    RSGTerritory::getTerritoryId,
                                    territory -> territory,
                                    (a, b) -> a
                            ));

                    Map<String, RSGCategory> categoriesMap = categoriesList.stream()
                            .collect(Collectors.toMap(
                                    RSGCategory::getCategoryId,
                                    category -> category,
                                    (a, b) -> a
                            ));

                    Map<String, RSGChannel> channelsMap = channelsList.stream()
                            .collect(Collectors.toMap(
                                    RSGChannel::getChannelId,
                                    channel -> channel,
                                    (a, b) -> a
                            ));

                    Map<String, RSGDealMaker> dealmakersMap = dealMakerList.stream()
                            .collect(Collectors.toMap(
                                    RSGDealMaker::getDealMakerId,
                                    dealmaker -> dealmaker,
                                    (a, b) -> a
                            ));

                    AtomicInteger missingCompanies = new AtomicInteger();

                    // Reuse this at the top of your method
                    Map<String, RSGCompany> aggregatedCompanies = new ConcurrentHashMap<>();

                    // update properties in AEM JCR
                    savePropertiesToJCR(propertiesList, serviceResourceResolver, logger);

                    // update categories in AEM JCR
                    saveCategoriesToJCR(categoriesList, serviceResourceResolver, logger);

                    for (RSGPGR pgr : pgrList) {

                        if (isolatedContractNumbers != null && isolatedContractNumbers.length > 0) {
                            boolean contractFound = Arrays.stream(isolatedContractNumbers)
                                    .anyMatch(icn -> pgr.getContractParentNo().equalsIgnoreCase(icn.trim()));
                            if (!contractFound) continue;
                            isIsolatedContracts = true;
                        }

                        RSGDLDICO dldico = dldicoMap.get(pgr.getContractParentNo());

                        String licenseeId = (dldico != null) ? dldico.getLicenseeId() : null;
                        if (StringUtils.isEmpty(licenseeId)) {
                            // skip if cannot map to licensee
                            logger.warn("licensee not found for contract {}", pgr.getContractParentNo());
                            continue;
                        }

                        // Resolve or create company
                        RSGCompany company = companyMap.get(licenseeId);

                        final String companyId = company.getCompanyCode();
                        final String companyName = company.getCompanyName();
                        final String companyCUGName = CAFConstants.COMPANY_CUG_NAME_PREFIX + companyId;
                        final RSGCompany.rsgCompanyType finalCompanyType = company.getCompanyType();

                        RSGCompany finalCompany = aggregatedCompanies.computeIfAbsent(
                                companyId,
                                id -> {
                                    RSGCompany newCompany = new RSGCompany();
                                    newCompany.setCompanyCode(companyId);
                                    newCompany.setCompanyName(companyName);
                                    newCompany.setCompanyCUGName(companyCUGName);
                                    newCompany.setCompanyType(finalCompanyType);
                                    return newCompany;
                                }
                        );

                        boolean inTerm = !config.isDoCheckTermDates() || (null != dldico && dldico.isInTerm());
                        boolean inFEStatus = CAFConstants.RSG_FULLY_EXECUTED_STATUS_CODE
                                .equalsIgnoreCase(null == dldico ? "no_match--" : dldico.getCurrentStatus());

                        // Build contract object once per loop
                        RSGContract contract = new RSGContract();
                        contract.setContractIndivNo(pgr.getContractIndivNo());
                        contract.setContractParentNo(pgr.getContractParentNo());
                        contract.setCompanyCode(finalCompany.getCompanyCode());
                        contract.setCompanyName(finalCompany.getCompanyName());
                        contract.setCategories(buildSpecificCategoryList(pgr.getCategoryIds(), categoriesMap));
                        contract.setTerritories(buildSpecificTerritoryList(pgr.getTerritoryIds(), territoriesMap));
                        contract.setSalesChannels(buildSpecificChannelList(pgr.getDistributionChannels(), channelsMap));
                        contract.setTermStartDt(null == dldico ? LocalDate.ofEpochDay(1) : dldico.getTermStartDt());
                        contract.setTermEndDt(null == dldico ? LocalDate.ofEpochDay(1) : dldico.getTermEndDt());
                        contract.setCurrentStatus(null == dldico ? "" : dldico.getCurrentStatus());
                        contract.setInTerm(inTerm);
                        contract.setDealMaker(getDealMaker(null == dldico ? "" : dldico.getDealMakerCode(), dealmakersMap));
                        contract.setProperties(buildSpecificPropertyList(pgr.getPropertyIds(), propertiesMap));
                        contract.setLoadDate(LocalDate.now());

                        // Add contract to master list (for enrichment)
                        enrichedContracts.add(contract);

                        // Also add it into the company’s own list
                        finalCompany.getContracts().add(contract);

                        // If it’s in-term and fully executed
                        if (inTerm && inFEStatus) {
                            uniqueInTermCompanies.add(finalCompany.getCompanyCode());
                            for (String rawPropertyId : pgr.getPropertyIds().split(CAFConstants.COMMA)) {
                                String pgrPropertyId = rawPropertyId.trim();
                                String pgrPropertyName = getPropertyName(propertiesList, pgrPropertyId);

                                pToC_map
                                        .computeIfAbsent(pgrPropertyId, k -> new ConcurrentHashMap<>())
                                        .computeIfAbsent(finalCompany.getCompanyCode(), cid -> {
                                            RSGInTermMapping termMapping = new RSGInTermMapping();
                                            termMapping.setPgrProductGroupId(pgr.getContractIndivNo());
                                            termMapping.setPgrContractNumber(pgr.getContractParentNo());
                                            termMapping.setCompanyId(finalCompany.getCompanyCode());
                                            termMapping.setCompanyName(finalCompany.getCompanyName());
                                            termMapping.setPropertyId(pgrPropertyId);
                                            termMapping.setPropertyName(pgrPropertyName);
                                            termMapping.setPgrPEStatus(false);
                                            return termMapping;
                                        });
                            }
                        }
                    }

                    // After loop finishes, add any company groups to AEM that do not exist, whether or not they have an active contract
                    List<RSGCompany> finalCompanyList = new ArrayList<>(aggregatedCompanies.values());

                    if (doCompanyCUGAdds) {
                        for (RSGCompany company : finalCompanyList) {

                            Group companyCUG = (Group) userManager.getAuthorizable(company.getCompanyCUGName());
                            CAFUtils.UserAndGroupUtils.processIndividualCompanyCUG(
                                    company, companyCUG,
                                    doReplicateGroups, replicator, replicationOptions, serviceResourceResolver
                            );
                        }
                    }

                    logger.info("[RSG] Skipped {} contracts due to missing company mappings", missingCompanies.get());

                    /** now that we know which mappings are valid, start jobs to make changes in AEM */
                    int numProperties = pToC_map.size();
                    int numUniqueCompanies = uniqueInTermCompanies.size();
                    logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "found {} unique properties with in-term pgrs", numProperties);
                    logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "found {} unique companies in-term pgrs", numUniqueCompanies);
                    logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "found {} non-unique in-term company-to-property pgr mappings", numIntermPtoC);
                    logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "found {} unique in-term company-to-property pgr mappings", numUniqueIntermPtoC);

                    context.incrementProgressCount(1);
                    context.log("Found " + numUniqueIntermPtoC + " unique inTermMappings.");

                    ConcurrentHashMap<String, List<String>> validMappings = new ConcurrentHashMap<>();

                    /** START POSITIVE JOBS **/
                    int positiveJobsCount = 0;
                    for (Map.Entry<String, ConcurrentHashMap<String, RSGInTermMapping>> entry : pToC_map.entrySet()) {

                        String propertyId = entry.getKey();
                        String propertyName = "";
                        List<String> companies = new ArrayList<>();

                        for (Map.Entry<String, RSGInTermMapping> cToDetailsEntry : entry.getValue().entrySet()) {

                            RSGInTermMapping inTermMapping = cToDetailsEntry.getValue();

                            if (StringUtils.isEmpty(propertyName)) {
                                propertyName = inTermMapping.getPropertyName();
                            }

                            companies.add(inTermMapping.getCompanyId());
                        }

                        // add to list for usage later in removal process
                        validMappings.put(propertyId, companies);

                        Map<String, Object> message = new ConcurrentHashMap<>();
                        message.put(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, true);
                        message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER, positiveJobsCount++);
                        message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, numProperties);
                        message.put(CAFConstants.RSG_MESSAGE_PROPERTY_ID, propertyId);
                        message.put(CAFConstants.RSG_MESSAGE_PROPERTY_NAME, propertyName);
                        message.put(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, doReplicateGroups);
                        message.put(CAFConstants.COMPANY_IDS, companies.toArray());

                        // start positive, ordered, access allowed job for property
                        if (doPositiveJobs) {
                            jobManager.addJob(CAFConstants.RSG_JOB_POSITIVE_TOPIC, message);
                        }
                    }

                    context.incrementProgressCount(1);
                    context.log("Added " + numUniqueIntermPtoC + " inTermMappings jobs");

                    long positiveEstimatedTime = System.currentTimeMillis() - positiveStartTime;
                    logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} spawning {} jobs to add company groups to property groups in and prelim parsing in {} milliseconds", doPositiveJobs ? "completed" : "skipped", positiveJobsCount, positiveEstimatedTime);


                    /** START REMOVAL PROCESS FOR REMOVING COMPANY GROUPS FROM PROPERTY GROUPS THEY SHOULD NO LONGER BE MEMBERS OF
                     *  and to handle edge cases where a property group is applied as a CUG on a folder that no longer has a matching RSG ID */
                    if (!isIsolatedContracts && config.isDoRemovals()) {

                        int negativeJobsCount = 1;
                        int inactivateJobsCount = 1;

                        logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "starting long process to identify company groups to remove from property groups, and to spawn removal jobs");
                        long removalStartTime = System.currentTimeMillis();

                        // spawn an unordered set of jobs, one job per property group, and the id numbers of the FE company groups associated with it, from the positive process above
                        // iterate through the JCR where the RSG property groups exist

                        // loop through all property groups once to get total count of existing property groups, for logging
                        ConcurrentHashMap<String, String> mapPropertyIdsAndNames = new ConcurrentHashMap<>();
                        Resource containerResource = serviceResourceResolver.getResource("/home/groups/" + CAFConstants.PROPERTY_CUG_INTERMEDIATE_PATH);
                        assert containerResource != null;
                        Iterator<Resource> propertyParentResourcesIt = containerResource.listChildren();
                        while (propertyParentResourcesIt.hasNext()) {
                            Iterator<Resource> propertyGroupResourcesIt = propertyParentResourcesIt.next().listChildren();
                            while (propertyGroupResourcesIt.hasNext()) {
                                Resource propertyGroupResource = propertyGroupResourcesIt.next();
                                if (propertyGroupResource.getResourceType().equalsIgnoreCase(UserConstants.NT_REP_GROUP)) {
                                    ValueMap valueMap = propertyGroupResource.getValueMap();
                                    String authorizableId = valueMap.get(UserConstants.REP_AUTHORIZABLE_ID, String.class);
                                    String propertyName = valueMap.get(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME, String.class);
                                    if (null == propertyName) {
                                        propertyName = "";
                                    }

                                    // parse the rsg property id
                                    String propertyId = StringUtils.substringAfterLast(authorizableId, CAFConstants.UNDERSCORE);

                                    mapPropertyIdsAndNames.put(propertyId, authorizableId + CAFConstants.STRING_DELIMITER_LEVEL_1 + propertyName);
                                }
                            }
                        }

                        // loop through found property groups to remove company groups from property groups
                        for (Map.Entry<String, String> entry : mapPropertyIdsAndNames.entrySet()) {

                            String propertyId = entry.getKey();
                            String strAuthorizableIdAndPropertyName = entry.getValue();

                            String[] authorizableIdAndPropertyName = strAuthorizableIdAndPropertyName.split(CAFConstants.STRING_DELIMITER_LEVEL_1);
                            String authorizableId = authorizableIdAndPropertyName[0];
                            String propertyName = authorizableIdAndPropertyName[1];

                            // get the property from the validMappings map. If not there,
                            /***  ... then all automated company groups will be removed from that property !! */
                            List<String> inTermCompanyIds = validMappings.get(propertyId);
                            if (null == inTermCompanyIds) { // handle null return value if there are in-term mappings for a property
                                inTermCompanyIds = new ArrayList<>();
                            }

                            Map<String, Object> message = new ConcurrentHashMap<>();
                            message.put(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, false);
                            message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER, negativeJobsCount++);
                            message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, mapPropertyIdsAndNames.size());
                            message.put(CAFConstants.RSG_MESSAGE_PROPERTY_GROUP_AUTHORIZABLE_ID, authorizableId);
                            message.put(CAFConstants.RSG_MESSAGE_PROPERTY_NAME, propertyName);
                            message.put(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, doReplicateGroups);
                            message.put(CAFConstants.COMMA_DELIMITED_COMPANY_GROUPS_TO_KEEP, inTermCompanyIds.toArray());

                            // start negative, unordered, access not allowed group removal job for property
                            if (doNegativeJobs) {
                                jobManager.addJob(CAFConstants.RSG_JOB_NEGATIVE_TOPIC, message);
                            }
                        }

                        long removalEstimatedTime = System.currentTimeMillis() - removalStartTime;
                        logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} spawning {} removal jobs in {} milliseconds", doNegativeJobs ? "completed" : "skipped", negativeJobsCount, removalEstimatedTime);

                        long inactivateCompaniesStartTime = System.currentTimeMillis();

                        // create a String list of delimited company Ids and Names for all company groups in AEM
                        // Will be evaluated for inactivation in Negative job
                        List<String> companyGroupStrings = new ArrayList<>();

                        // iterate all company groups in the expected location
                        // inactivate companies found to have no in-term contracts
                        Resource topLevelResource = serviceResourceResolver.getResource(CAFConstants.HOME_GROUPS_PATH
                                + CAFConstants.BACKSLASH
                                + CAFConstants.COMPANY_CUG_INTERMEDIATE_PATH);
                        if (null != topLevelResource) {
                            for (Resource parentFolderResource : topLevelResource.getChildren()) {
                                for (Resource companyGroupResource : parentFolderResource.getChildren()) {

                                    ValueMap valueMap = companyGroupResource.getValueMap();
                                    String authorizableId = valueMap.get(UserConstants.REP_AUTHORIZABLE_ID, String.class);

                                    String companyIdFromGroup = StringUtils.substringAfterLast(authorizableId, CAFConstants.UNDERSCORE);

                                    if (!uniqueInTermCompanies.contains(companyIdFromGroup)) {
                                        String companyName = valueMap.get(CAFConstants.DOTSLASH + CAFConstants.PROFILE_FIRSTNAME, String.class);
                                        if (null == companyName) {
                                            companyName = "";
                                        }

                                        companyGroupStrings.add(authorizableId
                                                + CAFConstants.STRING_DELIMITER_LEVEL_1 + companyName
                                                + CAFConstants.STRING_DELIMITER_LEVEL_1 + companyGroupResource.getPath());
                                    }
                                }
                            }

                            for (String companyGroupString : companyGroupStrings) {

                                String[] parts = companyGroupString.split(CAFConstants.STRING_DELIMITER_LEVEL_1);
                                String companyId = parts[0];
                                String companyName = parts[1];
                                String companyGroupNodePath = parts[2];

                                Map<String, Object> message = new ConcurrentHashMap<>();
                                message.put(CAFConstants.RSG_MESSAGE_READ_ACCESS_ALLOWED, false);
                                message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER, inactivateJobsCount++);
                                message.put(CAFConstants.RSG_MESSAGE_JOB_NUMBER_TOTAL, companyGroupStrings.size());
                                message.put(CAFConstants.RSG_MESSAGE_COMPANY_GROUP_AUTHORIZABLE_ID, companyId);
                                message.put(CAFConstants.RSG_MESSAGE_COMPANY_NAME, companyName);
                                message.put(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS, doReplicateGroups);
                                message.put(CAFConstants.NODE_PATH, companyGroupNodePath);

                                // start unordered inactivate company job
                                if (doInactivateJobs) {
                                    jobManager.addJob(CAFConstants.RSG_JOB_INACTIVATE_COMPANY_TOPIC, message);
                                }
                            }
                        }

                        long inactivateCompaniesEstimatedTime = System.currentTimeMillis() - inactivateCompaniesStartTime;
                        logger.info(CAFConstants.LOG_PREFIX_PROGRESS + "{} spawning {} inactivate company jobs in {} milliseconds", doInactivateJobs ? "completed" : "skipped", inactivateJobsCount, inactivateCompaniesEstimatedTime);

                        // todo: iterate through all property groups and check cugs for any property groups that don't match the ID, and remove them
                    }

                    String completedMsg = CAFConstants.LOG_PREFIX_COMPLETED + "done processing, kicked off jobs may still be running";
                    logger.debug(completedMsg);
                    context.incrementProgressCount(1);
                    context.log(completedMsg);

                    // Send both in-term and out-of-term data to Azure
                    sendContractsToAzure(enrichedContracts, runModesConfig.getRunModes(), externalizer.authorLink(serviceResourceResolver, "/"));

                }
            } catch (RepositoryException | ReplicationException e) {
                logger.error("RSG error", e);
            }

            if (config.isDoReplicateAllGroups() && doReplicateGroups) {
                replicateAllGroups();
            }

        }

        String successMsg = "Completed";
        context.log(successMsg);
        return context.result().message(successMsg).succeeded();
    }

    private void replicateAllGroups() {
        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_WRITE_NO_TRIGGER)) {

            // property groups
            Resource propertyGroupsRootResource = serviceResourceResolver.getResource(
                    CAFConstants.HOME_GROUPS_PATH + CAFConstants.BACKSLASH + CAFConstants.PROPERTY_CUG_INTERMEDIATE_PATH
            );
            if (null != propertyGroupsRootResource) {
                CAFUtils.replicateResourceAndTree(serviceResourceResolver, propertyGroupsRootResource, replicator);
            }

            // company groups
            Resource companyGroupsRootResource = serviceResourceResolver.getResource(
                    CAFConstants.HOME_GROUPS_PATH + CAFConstants.BACKSLASH + CAFConstants.COMPANY_CUG_INTERMEDIATE_PATH
            );
            if (null != companyGroupsRootResource) {
                CAFUtils.replicateResourceAndTree(serviceResourceResolver, companyGroupsRootResource, replicator);
            }

            // manual groups
            UserManager userManager = serviceResourceResolver.adaptTo(UserManager.class);
            if (null != userManager) {

                Session session = serviceResourceResolver.adaptTo(Session.class);
                Iterator<Authorizable> iter = userManager.findAuthorizables(JcrConstants.JCR_PRIMARYTYPE, "rep:Group");

                while (iter.hasNext()) {
                    Authorizable group = iter.next();
                    if (group.getID().startsWith("m_") || group.getID().startsWith("M_")) {
                        replicator.replicate(session, ReplicationActionType.ACTIVATE, group.getPath());
                    }
                }
            }
        } catch (RepositoryException | ReplicationException e) {
            logger.error("error", e);
        }
    }

    public ChannelSftp getChannelSFTP() throws JSchException {

        JSch jsch = new JSch();
        com.jcraft.jsch.Session jschSession;

        String host = config.getRsgHostname();
        int port = config.getRsgPort();
        logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "host {}, port {}", host, port);
        jschSession = jsch.getSession(config.getRsgU(), host, port);
        jschSession.setPassword(config.getRsgP());

                /* turning off strict host checking to prevent the following exception for sftp:
                /* "com.jcraft.jsch.JSchException: UnknownHostKey: {hostname}. RSA key fingerprint is .. " */
        Properties config = new Properties();
        config.put("StrictHostKeyChecking", "no");
        jschSession.setConfig(config);

        jschSession.connect();

        ChannelSftp channelSftp = (ChannelSftp) jschSession.openChannel("sftp");

        channelSftp.connect();

        return channelSftp;
    }

    private List<RSGCompany> createLicenseesList(String csvFilename, ChannelSftp channelSftp, RSGCompany.rsgCompanyType companyType) throws SftpException, IOException {
        List<RSGCompany> licenseeList = new ArrayList<>();

        Iterable<CSVRecord> records = getRecords(csvFilename, channelSftp);
        for (CSVRecord record : records) {
            RSGCompany company = new RSGCompany();

            company.setCompanyType(companyType);

            company = setSharedCompanyProperties(record, company);
            if (companyType.equals(RSGCompany.rsgCompanyType.Agent)) {
                company.setZip(record.get(12));
            } else if (companyType.equals(RSGCompany.rsgCompanyType.Licensee)) {
                company.setWebsite(record.get(12));
                company.setZip(record.get(13));
            }

            licenseeList.add(company);
        }

        return licenseeList;
    }

    private List<RSGProperty> createPropertiesList(ChannelSftp channelSftp) throws SftpException, IOException {
        List<RSGProperty> propertiesList = new ArrayList<>();

        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_PROPERTIES, channelSftp);
        for (CSVRecord record : records) {
            RSGProperty property = new RSGProperty();

            property.setPropertyId(record.get(0));
            property.setPropertyName(record.get(1));

            propertiesList.add(property);
        }
        return propertiesList;
    }

    private List<RSGPGR> createFullPGRList(ChannelSftp channelSftp) throws SftpException, IOException {
        List<RSGPGR> pgrList = new ArrayList<>();

        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_PRODUCT_GROUP_RIGHTS, channelSftp);
        for (CSVRecord record : records) {
            RSGPGR pgr = new RSGPGR();

            String strStartDate = record.get(8);
            String strEndDate = record.get(9);
            DateTimeFormatter startDateFormatter = null;
            DateTimeFormatter endDateFormatter = null;

            try {
                // TODO: add time zones support

                // set start date. in spreadsheet can be either MM/dd/yyyy or dd-MM-yyyy
                if (strStartDate.contains("/")) {
                    startDateFormatter = DateTimeFormatter.ofPattern("MM/dd/yyyy");
                } else {
                    startDateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
                }
                pgr.setStartDate(LocalDate.parse(strStartDate, startDateFormatter));

                // set end date
                if (strEndDate.contains("/")) {
                    endDateFormatter = DateTimeFormatter.ofPattern("MM/dd/yyyy");
                } else {
                    endDateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
                }
                pgr.setEndDate(LocalDate.parse(strEndDate, endDateFormatter));
            } catch (DateTimeParseException dateException) {
                logger.error(CAFConstants.LOG_PREFIX_PROGRESS + "cannot parse dates for contract {}", pgr.getContractParentNo());
            }

            pgr.setContractIndivNo(record.get(0));
            pgr.setContractParentNo(record.get(1));
            pgr.setPropertyIds(record.get(2));
            pgr.setCategoryIds(record.get(3));
            pgr.setTerritoryIds(record.get(4));
            pgr.setDistributionChannels(record.get(5));
            pgr.setNumberOfSamples(record.get(6));
            pgr.setAssetReleaseFlag(record.get(7));

            // valid date/time range?
            LocalDate timeNow = LocalDate.now();
            boolean inTerm = null != pgr.getStartDate() && null != pgr.getEndDate()
                    && timeNow.isAfter(pgr.getStartDate())
                    && timeNow.isBefore(pgr.getEndDate());

            pgr.setInTerm(inTerm);

            pgrList.add(pgr);
        }

        return pgrList;
    }

    private List<RSGDLDICO> createDldicoList(ChannelSftp channelSftp) throws SftpException, IOException {

        List<RSGDLDICO> dldicoList = new ArrayList<>();
        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_DLDICO, channelSftp);

        for (CSVRecord record : records) {
            RSGDLDICO dldico = new RSGDLDICO();

            String strStartDate = record.get(9);
            String strEndDate = record.get(10);
            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
            // DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("dd-MMM-yy");

            // TODO: add time zones support

            strStartDate = reformDate(strStartDate);
            strEndDate = reformDate(strEndDate);

            try {
                if (!StringUtils.isEmpty(strStartDate)) {
                    dldico.setTermStartDt(LocalDate.parse(strStartDate, dateFormatter));
                }
            } catch (DateTimeParseException e) {
                logger.error(CAFConstants.LOG_PREFIX_ERROR + "could not parse as datetime: " + strStartDate);
            }

            try {
                if (!StringUtils.isEmpty(strEndDate)) {
                    dldico.setTermEndDt(LocalDate.parse(strEndDate, dateFormatter));
                }
            } catch (DateTimeParseException e) {
                logger.error(CAFConstants.LOG_PREFIX_ERROR + "could not parse as datetime: " + strEndDate);
            }

            dldico.setCpo(record.get(0));
            dldico.setCpoPg(record.get(1));
            dldico.setName1(record.get(2));
            dldico.setName2(record.get(3));
            dldico.setDivision(record.get(4));
            dldico.setOfficeLocation(record.get(5));
            dldico.setCurrentStatus(record.get(6));
            dldico.setSell(record.get(7));
            dldico.setLcat(record.get(8));

            dldico.setCudt(record.get(11));
            dldico.setLicenseeId(record.get(12));
            dldico.setAdmn(record.get(13));
            dldico.setBlk2(record.get(14));
            dldico.setAgno(record.get(15));
            dldico.setPropertyId(record.get(16));
            dldico.setTerritoryCode(record.get(17));
            dldico.setExfl(record.get(18));
            dldico.setCurrency(record.get(19));
            dldico.setMinGuarantee(record.get(20));
            dldico.setAdvance(record.get(21));
            dldico.setRoyalty(record.get(22));
            dldico.setMarketStartDt(record.get(23));
            dldico.setMarketEndDt(record.get(24));
            dldico.setOnShelfStartDt(record.get(25));
            dldico.setOnShelfEndDt(record.get(26));
            dldico.setRoyaltyPercent(record.get(27));
            dldico.setRoyaltyType(record.get(28));
            dldico.setFirstStatementDt(record.get(29));
            dldico.setStatementFreq(record.get(30));
            dldico.setStatementNumberDaysDue(record.get(31));
            dldico.setSellOff(record.get(32));
            dldico.setNumberOfSamples(record.get(33));
            dldico.setCommitment(record.get(34));
            dldico.setContingency(record.get(35));
            dldico.setCommitmentText(record.get(36));
            dldico.setContingencyText(record.get(37));
            dldico.setCommentsText(record.get(38));
            dldico.setInternalText(record.get(39));
            dldico.setNameAndLikenessText(record.get(40));
            dldico.setProductDetailText(record.get(41));
            dldico.setSpecialTermsText(record.get(42));
            dldico.setBusinessUnit(record.get(43));
            dldico.setStrataMngrId(record.get(44));
            dldico.setMmbIncomingManager(record.get(45));
            dldico.setLicenseType(record.get(46));
            dldico.setDealMakerCode(record.get(47));
            dldico.setCategoryCode(record.get(48));
            dldico.setCreativeReviewerId(record.get(49));
            dldico.setCreativeReviewerName(record.get(50));
            dldico.setAssetReleaseDate(record.get(51));
            dldico.setAssetReleaseFlag(record.get(52));
            dldico.setFullyExecutedFlag(record.get(53));

            LocalDate timeNow = LocalDate.now();
            dldico.setInTerm(null != dldico.getTermStartDt() && null != dldico.getTermEndDt()
                    && timeNow.isAfter(dldico.getTermStartDt())
                    && timeNow.isBefore(dldico.getTermEndDt()));

            dldicoList.add(dldico);
        }

        return dldicoList;
    }

    private List<RSGTerritory> createTerritoryList(ChannelSftp channelSftp) throws SftpException, IOException {

        List<RSGTerritory> territoryList = new ArrayList<>();
        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_TERRITORIES, channelSftp);

        for (CSVRecord record : records) {
            RSGTerritory territory = new RSGTerritory();

            territory.setTerritoryId(record.get(0));
            territory.setTerritoryName(record.get(1));
            territory.setTerritoryParent(record.get(2));
            territoryList.add(territory);
        }

        return territoryList;
    }

    private List<RSGCategory> createCategoryList(ChannelSftp channelSftp) throws SftpException, IOException {

        List<RSGCategory> categoryList = new ArrayList<>();
        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_CATEGORIES, channelSftp);

        for (CSVRecord record : records) {
            RSGCategory category = new RSGCategory();

            category.setCategoryId(record.get(0));
            category.setCategoryName(record.get(1));
            category.setCategoryParentId(record.get(2));
            category.setCategoryLevel(record.get(3));
            categoryList.add(category);
        }

        return categoryList;
    }

    private List<RSGChannel> createChannelList(ChannelSftp channelSftp) throws SftpException, IOException {

        List<RSGChannel> channelList = new ArrayList<>();
        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_CHANNELS, channelSftp);

        for (CSVRecord record : records) {
            RSGChannel channel = new RSGChannel();

            channel.setChannelId(record.get(0));
            channel.setChannelName(record.get(1));
            channel.setChannelParent(record.get(2));
            channelList.add(channel);
        }

        return channelList;
    }

    private List<RSGDealMaker> createDealMakerList(ChannelSftp channelSftp) throws SftpException, IOException {

        List<RSGDealMaker> dealMakerList = new ArrayList<>();
        Iterable<CSVRecord> records = getRecords(CAFConstants.CSV_FILENAME_DEALMAKER, channelSftp);

        for (CSVRecord record : records) {
            RSGDealMaker dealMaker = new RSGDealMaker();

            dealMaker.setDealMakerId(record.get(0));
            dealMaker.setDealMakerId(record.get(1));
            dealMaker.setDealMakerEmail(record.get(2));
            dealMakerList.add(dealMaker);
        }

        return dealMakerList;
    }

    private String reformDate(String strDate) {

        strDate = strDate.toLowerCase().replace("jan", "01");
        strDate = strDate.toLowerCase().replace("feb", "02");
        strDate = strDate.toLowerCase().replace("mar", "03");
        strDate = strDate.toLowerCase().replace("apr", "04");
        strDate = strDate.toLowerCase().replace("may", "05");
        strDate = strDate.toLowerCase().replace("jun", "06");
        strDate = strDate.toLowerCase().replace("jul", "07");
        strDate = strDate.toLowerCase().replace("aug", "08");
        strDate = strDate.toLowerCase().replace("sep", "09");
        strDate = strDate.toLowerCase().replace("oct", "10");
        strDate = strDate.toLowerCase().replace("nov", "11");
        strDate = strDate.toLowerCase().replace("dec", "12");

        return strDate;
    }

    private Iterable<CSVRecord> getRecords(String filename, ChannelSftp channelSftp) throws IOException, SftpException {
        Iterable<CSVRecord> records = null;

        logger.debug(CAFConstants.LOG_PREFIX_PROGRESS + "getting file from SFTP: " + filename);

        InputStream is = channelSftp.get(config.getRsgFolder() + "/" + filename);
        Reader in = new InputStreamReader(is);

        if (filename.equals(CAFConstants.CSV_FILENAME_LICENSEE_CONTACTS)) {
            in = correctCSVAnomalies(in);
        }

        records = CSVFormat.DEFAULT.parse(in);

        return records;
    }

    private RSGUser setSharedUserProperties(CSVRecord record, RSGUser user, List<RSGCompany> companyList) {
        user.setCompanyCode(record.get(0));
        user.setStatusName(record.get(1));
        user.setContactID(record.get(2));
        user.setFirstName(record.get(3));
        user.setMiddleName(record.get(4));
        user.setLastName(record.get(5));
        user.setJobTitle(record.get(6));
        user.setDisplayName(record.get(7));
        user.setPhoneBusiness(record.get(8));
        user.setPhoneCell(record.get(9));
        user.setFax(record.get(10));
        user.setEmailAddress1(record.get(11));
        user.setEmailAddress2(record.get(12));
        user.setAddress1(record.get(13));
        user.setAddress2(record.get(14));
        user.setCity(record.get(15));
        user.setState(record.get(16));
        user.setCountry(record.get(17));
        user.setZipCode(record.get(18));

        addUserToCompany(user, companyList);

        return user;
    }

    public static void savePropertiesToJCR(List<RSGProperty> propertiesList, ResourceResolver serviceResourceResolver, Logger logger) {
        Session session = serviceResourceResolver.adaptTo(Session.class);
        if (session == null) {
            logger.error("Unable to get JCR session from resolver.");
            return;
        }

        String basePath = "/content/caf-data/rsg/properties";

        try {
            // Ensure base folder exists
            JcrUtils.getOrCreateByPath(basePath, "sling:Folder", session);

            for (RSGProperty property : propertiesList) {
                String propertyId = property.getPropertyId();
                if (StringUtils.isBlank(propertyId) || propertyId.length() < 4) {
                    logger.warn("Skipping invalid property ID: {}", property);
                    continue;
                }

                // Create an intermediate folder by first 2 digits
                String folderName = propertyId.substring(0, 2);
                JcrUtils.getOrCreateByPath(
                        basePath + "/" + folderName,
                        "sling:Folder",
                        session
                );

                // Create or update the category node
                Node propertyNode = JcrUtils.getOrCreateByPath(
                        basePath + "/" + folderName + "/" + propertyId,
                        "nt:unstructured",
                        session
                );

                propertyNode.setProperty("propertyId", property.getPropertyId());
                propertyNode.setProperty("propertyName", property.getPropertyName());
                propertyNode.setProperty("jcr:lastModified", Calendar.getInstance());
            }

            session.save();
            logger.info("Successfully stored {} properties under {}", propertiesList.size(), basePath);

        } catch (RepositoryException e) {
            logger.error("Error saving properties to JCR: {}", e.getMessage(), e);
        }
    }

    public static void saveCategoriesToJCR(List<RSGCategory> categoriesList, ResourceResolver serviceResourceResolver, Logger logger) {
        Session session = serviceResourceResolver.adaptTo(Session.class);
        if (session == null) {
            logger.error("Unable to get JCR session from resolver.");
            return;
        }

        String basePath = "/content/caf-data/rsg/categories";

        try {
            // Ensure base folder exists
            JcrUtils.getOrCreateByPath(basePath, "sling:Folder", session);

            for (RSGCategory category : categoriesList) {
                String categoryId = category.getCategoryId();
                if (StringUtils.isBlank(categoryId) || categoryId.length() < 4) {
                    logger.warn("Skipping invalid category ID: {}", categoryId);
                    continue;
                }

                // Create an intermediate folder by first 2 digits
                String folderName = categoryId.substring(0, 2);
                JcrUtils.getOrCreateByPath(
                        basePath + "/" + folderName,
                        "sling:Folder",
                        session
                );

                // Create or update the category node
                Node categoryNode = JcrUtils.getOrCreateByPath(
                        basePath + "/" + folderName + "/" + categoryId,
                        "nt:unstructured",
                        session
                );

                categoryNode.setProperty("categoryId", category.getCategoryId());
                categoryNode.setProperty("categoryName", category.getCategoryName());
                categoryNode.setProperty("categoryParentId", category.getCategoryParentId());
                categoryNode.setProperty("categoryLevel", category.getCategoryLevel());
                categoryNode.setProperty("jcr:lastModified", Calendar.getInstance());
            }

            session.save();
            logger.info("Successfully stored {} categories under {}", categoriesList.size(), basePath);

        } catch (RepositoryException e) {
            logger.error("Error saving categories to JCR: {}", e.getMessage(), e);
        }
    }

    private RSGCompany setSharedCompanyProperties(CSVRecord record, RSGCompany company) {
        company.setCompanyCode(record.get(0));
        company.setCompanyName(record.get(1));
        company.setAddress1(record.get(2));
        company.setAddress2(record.get(3));
        company.setAddress3(record.get(4));
        company.setAddress4(record.get(5));
        company.setAddress5(record.get(6));
        company.setCity(record.get(7));
        company.setStateCode(record.get(8));
        company.setCountry(record.get(9));
        company.setPhone(record.get(10));
        company.setFax(record.get(11));

        return company;
    }

    private void addUserToCompany(RSGUser user, List<RSGCompany> companyList) {
        if (null != user && !user.getCompanyCode().equals("")) {
            for (RSGCompany company : companyList) {
                if (company.getCompanyCode().equals(user.getCompanyCode())) {
                    List<RSGUser> users = new ArrayList<>(company.getUsers());
                    users.add(user);
                    company.setUsers(users);
                    break;
                }
            }
        }
    }

    private Reader correctCSVAnomalies(Reader initialReader)
            throws IOException {
        char[] arr = new char[8 * 1024];
        StringBuilder buffer = new StringBuilder();
        int numCharsRead;
        while ((numCharsRead = initialReader.read(arr, 0, arr.length)) != -1) {
            buffer.append(arr, 0, numCharsRead);
        }
        initialReader.close();
        String _string = buffer.toString();

        _string = _string.replaceAll("Robert \"Joe\"", "Robert Joe");

        Reader targetReader = new StringReader(_string);

        return targetReader;
    }

    private String getPropertyName(List<RSGProperty> propertiesList, String propertyId) {
        String propertyName = "";

        if (null != propertiesList) {
            for (RSGProperty property : propertiesList) {
                if (property.getPropertyId().equals(propertyId)) {
                    propertyName = property.getPropertyName();
                    break;
                }
            }
            return CAFUtils.cleanString(propertyName).toUpperCase();
        } else {
            return "";
        }
    }

    private boolean validateExistingRSGPropertyGroupMembership(Group companyGroup, Group parentGroup, ConcurrentHashMap<String, ConcurrentHashMap<String, RSGInTermMapping>> pToC_map) throws RepositoryException {
        boolean doRemoval = false;

        String parentGroupName = parentGroup.getPrincipal().getName();
        if (parentGroupName.startsWith(CAFConstants.PROPERTY_CUG_NAME_PREFIX)) {
            String[] pgParts = parentGroupName.split("_");
            String propertyId = pgParts[pgParts.length - 1];

            if (null == pToC_map) {
                return true;
            }

            ConcurrentHashMap<String, RSGInTermMapping> cToDetails_Map = pToC_map.get(propertyId);

            if (null == cToDetails_Map) {
                return true;
            }

            String companyGroupName = companyGroup.getPrincipal().getName();
            String[] companyParts = companyGroupName.split("_");
            String companyId = companyParts[companyParts.length - 1];

            doRemoval = cToDetails_Map.containsKey(companyId);
        }

        return doRemoval;
    }

    private void sendContractsToAzure(List<RSGContract> enrichedContracts, List<String> env, String host) {
        if (enrichedContracts.isEmpty()) {
            logger.warn("No contracts to send to Azure.");
            return;
        }

        final String azureUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_upload_rsgdata_uri();
        final String azureManifestUrl = azureFunctionsConfig.getAzure_base_url() + azureFunctionsConfig.getAzure_upload_rsgdata_manifest_uri();
        final String azureCode = azureFunctionsConfig.getAzure_key();
        final String azureKeyHeader = CAFConstants.AZURE_FUNCTIONS_KEY_HEADER;

        final int batchSize = 1000;
        final int totalContracts = enrichedContracts.size();
        final int totalBatches = (int) Math.ceil((double) totalContracts / batchSize);
        final String sessionId = UUID.randomUUID().toString();

        Gson gson = new GsonBuilder()
                .registerTypeAdapter(LocalDate.class, new CAFUtils.LocalDateAdapter())
                .setDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'")
                .create();

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            for (int i = 0; i < totalContracts; i += batchSize) {
                int end = Math.min(i + batchSize, totalContracts);
                List<RSGContract> batch = enrichedContracts.subList(i, end);

                Map<String, Object> rsgBundle = Map.of(
                        "sessionId", sessionId,
                        "environment", env,
                        "host", host,
                        "contracts", batch,
                        "metadata", Map.of(
                                "batchIndex", i / batchSize + 1,
                                "totalBatches", totalBatches,
                                "batchContractsCount", batch.size(),
                                "exportType", "enriched-contracts"
                        )
                );

                String jsonPayload = gson.toJson(rsgBundle);
                byte[] gzipBytes = gzipCompress(jsonPayload);

                HttpPost httpPost = new HttpPost(azureUrl);
                httpPost.setHeader("Accept", CAFConstants.APPLICATION_JSON);
                httpPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
                httpPost.setHeader("Content-Encoding", "gzip");
                httpPost.setHeader(azureKeyHeader, azureCode);
                httpPost.setHeader("x-session-id", sessionId);
                httpPost.setHeader("x-batch-index", String.valueOf(i / batchSize + 1));
                httpPost.setHeader("x-total-batches", String.valueOf(totalBatches));

                httpPost.setEntity(new ByteArrayEntity(gzipBytes));
                try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                    int code = response.getStatusLine().getStatusCode();
                    if (code < 200 || code >= 300)
                        logger.warn("Azure upload failed: {} {}", code, EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));
                }
            }

            // Manifest (non-gzip)
            Map<String, Object> manifest = Map.of(
                    "sessionId", sessionId,
                    "totalBatches", totalBatches,
                    "totalContracts", totalContracts,
                    "generatedAt", LocalDate.now().toString(),
                    "environment", env,
                    "notes", "AEM CAF RSG Orchestration Manifest"
            );

            HttpPost manifestPost = new HttpPost(azureManifestUrl);
            manifestPost.setHeader("Content-Type", CAFConstants.APPLICATION_JSON);
            manifestPost.setHeader(azureKeyHeader, azureCode);
            manifestPost.setEntity(new StringEntity(gson.toJson(manifest), StandardCharsets.UTF_8));
            httpClient.execute(manifestPost);

        } catch (Exception ex) {
            logger.error("Azure upload failed", ex);
        }
    }

    private List<RSGProperty> buildSpecificPropertyList(String keys, Map<String, RSGProperty> propertyMap) {
        if (StringUtils.isEmpty(keys)) return Collections.emptyList();

        String[] ids = keys.split(",");
        List<RSGProperty> result = new ArrayList<>(ids.length);

        for (String id : ids) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty()) {
                RSGProperty source = propertyMap.get(trimmed);
                if (source != null) {
                    RSGProperty clone = new RSGProperty();
                    clone.setPropertyId(source.getPropertyId());
                    clone.setPropertyName(source.getPropertyName());
                    result.add(clone);
                }
            }
        }

        return result;
    }

    private List<RSGCategory> buildSpecificCategoryList(String keys, Map<String, RSGCategory> categoryMap) {
        if (StringUtils.isEmpty(keys)) return Collections.emptyList();

        String[] ids = keys.split(",");
        List<RSGCategory> result = new ArrayList<>(ids.length);

        for (String id : ids) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty()) {
                RSGCategory source = categoryMap.get(trimmed);
                if (source != null) {
                    RSGCategory clone = new RSGCategory();
                    clone.setCategoryId(source.getCategoryId());
                    clone.setCategoryName(source.getCategoryName());
                    clone.setCategoryParentId(source.getCategoryParentId());
                    clone.setCategoryLevel(source.getCategoryLevel());
                    result.add(clone);
                }
            }
        }

        return result;
    }

    private List<RSGTerritory> buildSpecificTerritoryList(String keys, Map<String, RSGTerritory> territoryMap) {
        if (StringUtils.isEmpty(keys)) return Collections.emptyList();

        String[] ids = keys.split(",");
        List<RSGTerritory> result = new ArrayList<>(ids.length);

        for (String id : ids) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty()) {
                RSGTerritory source = territoryMap.get(trimmed);
                if (source != null) {
                    RSGTerritory clone = new RSGTerritory();
                    clone.setTerritoryId(source.getTerritoryId());
                    clone.setTerritoryName(source.getTerritoryName());
                    clone.setTerritoryParent(source.getTerritoryParent());
                    result.add(clone);
                }
            }
        }

        return result;
    }

    private List<RSGChannel> buildSpecificChannelList(String keys, Map<String, RSGChannel> channelMap) {
        if (StringUtils.isEmpty(keys)) return Collections.emptyList();

        String[] ids = keys.split(",");
        List<RSGChannel> result = new ArrayList<>(ids.length);

        for (String id : ids) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty()) {
                RSGChannel source = channelMap.get(trimmed);
                if (source != null) {
                    RSGChannel clone = new RSGChannel();
                    clone.setChannelId(source.getChannelId());
                    clone.setChannelName(source.getChannelName());
                    clone.setChannelParent(source.getChannelParent());
                    result.add(clone);
                }
            }
        }

        return result;
    }

    private RSGDealMaker getDealMaker(String id, Map<String, RSGDealMaker> dealMakerMap) {
        RSGDealMaker result = new RSGDealMaker();

        String trimmed = id.trim();
        if (!trimmed.isEmpty()) {
            RSGDealMaker source = dealMakerMap.get(trimmed);
            if (source != null) {
                RSGDealMaker clone = new RSGDealMaker();
                clone.setDealMakerId(source.getDealMakerId());
                clone.setDealMakerName(source.getDealMakerName());
                clone.setDealMakerEmail(source.getDealMakerEmail());
                result = clone;
            }
        }

        return result;
    }

    /**
     * Utility to split comma-delimited strings into trimmed lists
     */
    private List<String> splitToList(String raw) {
        if (StringUtils.isEmpty(raw)) return Collections.emptyList();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());
    }

    // --- Helper: gzipCompress ---
    private static byte[] gzipCompress(String input) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzipOS = new GZIPOutputStream(bos)) {
            gzipOS.write(input.getBytes(StandardCharsets.UTF_8));
        }
        return bos.toByteArray();
    }
}

                            /* AgentContact.csv
                records = getRecords("AgentContact.csv", channelSftp);`
                for (CSVRecord record : records) {
                    RSGUser user = new RSGUser();

                    user.setUserType(RSGUser.RSGUserType.Agent);
                    user = setSharedUserProperties(record, user, companyList);

                    addUserToCompany(user, companyList);
                }*/

                /* LicenseeContact.csv
                records = getRecords("LicenseeContact.csv", channelSftp);
                for (CSVRecord record : records) {
                    RSGUser user = new RSGUser();

                    user.setUserType(RSGUser.RSGUserType.Licensee);
                    user = setSharedUserProperties(record, user, companyList);

                    addUserToCompany(user, companyList);
                }
*/