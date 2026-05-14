package com.nbc.ubd.caf.core.jobs;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.CAFEventAuditingService;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = JobConsumer.class,
        immediate = true, name="CAF_Add_Audit_Entries_Consumer_Job",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Add Audit Entries Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_ADD_AUDIT_ENTRIES})
public class AddAuditEntriesConsumerJob implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient CAFEventAuditingService auditingService;

    @Override
    public JobResult process(Job job) {

        String[] assetPaths = job.getProperty(CAFConstants.MULTI_ASSET_PATHS, String[].class);
        String userId = job.getProperty(CAFConstants.USER_ID, String.class);
        String eventName = job.getProperty(CAFConstants.EVENT, String.class);

        for (String assetPath : assetPaths) {
            if (eventName.equalsIgnoreCase(CAFConstants.ASSET_DOWNLOADED)) {
                auditingService.addDownloadEntry(userId, assetPath);
            } else if (eventName.equalsIgnoreCase(CAFConstants.CAF_TERMS_ACCEPTED)) {
                auditingService.addCAFTermsAgreementEntry(userId, assetPath);
            }
        }

        logger.debug("{} {} audit entries created for {}", assetPaths.length, eventName, userId);

        return JobResult.OK;
    }
}