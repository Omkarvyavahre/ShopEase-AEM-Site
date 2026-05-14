package com.nbc.ubd.caf.core.workflow;

import com.adobe.granite.workflow.WorkflowException;
import com.adobe.granite.workflow.WorkflowSession;
import com.adobe.granite.workflow.exec.WorkItem;
import com.adobe.granite.workflow.exec.Workflow;
import com.adobe.granite.workflow.exec.WorkflowData;
import com.adobe.granite.workflow.exec.WorkflowProcess;
import com.adobe.granite.workflow.metadata.MetaDataMap;
import com.day.cq.commons.jcr.JcrConstants;
import com.day.cq.dam.api.DamConstants;
import com.nbc.ubd.caf.core.config.PullFolderMetadataConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import java.util.*;

@Component(service = WorkflowProcess.class, immediate = true, property = { "process.label=CAF - Propagate folder-level metadata to child assets/folders when asset or folder is updated" })
public class PullFolderMetadata implements WorkflowProcess {

    @Reference
    private transient RunModesConfig runModesConfig;

    @Reference
    private transient PullFolderMetadataConfig pullFolderMetadataConfig;

    @Reference
    private transient JobManager jobManager;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public void execute(WorkItem workItem, WorkflowSession workflowSession, MetaDataMap args) throws WorkflowException {

        Workflow workflow = workItem.getWorkflow();
        WorkflowData workflowData = workItem.getWorkflowData();
        String itemPath = workItem.getContentPath();

        if (itemPath.startsWith(CAFConstants.CAF_DAM_ROOT)) {

            try (final ResourceResolver workflowResourceResolver = workflowSession.adaptTo(ResourceResolver.class)) {

                if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {

                    if (pullFolderMetadataConfig.isDisable_execution()) {
                        logger.info("workflow process step is disabled via event var. exiting");
                        return;
                    }

                    logger.debug("running for {}", itemPath);

                    if (null == workflowResourceResolver) {
                        String msg = "Resource resolver is null";
                        logger.error(msg);
                        throw new WorkflowException(msg);
                    }

                    Node rootFolderMetadataNode = null;
                    boolean forceFoldersValues = false;
                    boolean doMainMetadata = true;
                    boolean doWatermarkingMetadata = true;

                    // get values from workflow metadata. Would be populated if the folder propagation job kicked off this workflow
                    if (null != workflowData) {
                        MetaDataMap metadataMap = workflowData.getMetaDataMap();
                        if (null != metadataMap) {
                            if (metadataMap.containsKey(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH)) {
                                String rootFolderPath = (String) metadataMap.get(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH);
                                Resource rootFolderMetadataResource = workflowResourceResolver.getResource(rootFolderPath + CAFConstants.BACKSLASH + CAFConstants.JCR_CONTENT_METADATA);
                                if (null != rootFolderMetadataResource) {
                                    forceFoldersValues = true;
                                    rootFolderMetadataNode = rootFolderMetadataResource.adaptTo(Node.class);

                                    if (metadataMap.containsKey(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_CAF_TAGS)) {
                                        String value = (String) metadataMap.get(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_CAF_TAGS);
                                        if (!StringUtils.isEmpty(value)) {
                                            doMainMetadata = value.equalsIgnoreCase("true");
                                        }
                                    }

                                    if (metadataMap.containsKey(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_WATERMARKING_PROFILE)) {
                                        String value = (String) metadataMap.get(CAFConstants.CAF_WORKFLOW_VARIABLE_PROPAGATION_WATERMARKING_PROFILE);
                                        if (!StringUtils.isEmpty(value)) {
                                            doWatermarkingMetadata = value.equalsIgnoreCase("true");
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!doMainMetadata && !doWatermarkingMetadata) {
                        String msg = "all doTabs false, exiting";
                        logger.debug(msg);
                        return;
                    }

                    Resource changedResource = workflowResourceResolver.getResource(itemPath);

                    if (null != changedResource
                            && !changedResource.getName().equals(DamConstants.RENDITIONS_FOLDER)) {

                        Node changedNode = changedResource.adaptTo(Node.class);

                        if (null != changedNode) {

                            Node metadataNode = changedNode;

                            if (changedNode.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                                    || changedNode.isNodeType(JcrResourceConstants.NT_SLING_FOLDER)) {

                                Node jcrcontentNode = changedNode.getNode(JcrConstants.JCR_CONTENT);
                                if (null != jcrcontentNode) {

                                    // if a folder, make sure the folder has the proper schema applied
                                    ensureMetadataSchemas(jcrcontentNode, itemPath);

                                    // ensure jcr:content/metadata node
                                    if (!jcrcontentNode.hasNode(DamConstants.METADATA_FOLDER)) {
                                        metadataNode = jcrcontentNode.addNode(DamConstants.METADATA_FOLDER);
                                    } else {
                                        metadataNode = jcrcontentNode.getNode(DamConstants.METADATA_FOLDER);
                                    }
                                }
                            }

                            if (metadataNode.getPath().endsWith(CAFConstants.JCR_CONTENT_METADATA)) {

                                Node objectTopNode = metadataNode.getParent().getParent();

                                if (objectTopNode.isNodeType(DamConstants.NT_DAM_ASSET)
                                        || objectTopNode.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                                        || objectTopNode.isNodeType(JcrResourceConstants.NT_SLING_FOLDER)) {

                                    Value[] studioTag = null;
                                    Value[] ipFamilyTag = null;
                                    Value[] propertyTag = null;
                                    Value[] contentEngineTag = null;
                                    Value[] assetTypeTag = null;
                                    Value[] countryTag = null;
                                    Value[] categoryTag = null;
                                    Value[] eventTypeTag = null;
                                    Value[] characterTag = null;
                                    Value[] talentTag = null;
                                    Value[] partnerTag = null;
                                    Value[] restrictionsTag = null;
                                    Value[] onShelfYearTag = null;
                                    String relatedGuide = null;
                                    String description = null;
                                    Value[] seasontypeTag = null;
                                    Value[] yearTag = null;
                                    Calendar embargoEndDatePoD = null;
                                    Calendar embargoEndDate = null;
                                    String assetState = null;
                                    Value[] rsgPropertyIds = null;

                                    //watermarking values
                                    String wmPageLevel = null;
                                    String wmImageLevel = null;
                                    Value[] wmImageLevelFileTypes = null;
                                    String wmFormattingText = null;
                                    String wmFormattingPosition = null;
                                    String wmFormattingWeight = null;
                                    String wmFormattingFontStyle = null;

                                    //Parks metadata
                                    Value[] eventTag = null;
                                    Value[] parkTag = null;
                                    Value[] hotelTag = null;
                                    Value[] resortTag = null;
                                    Value[] keywordsArray = null;

                                    //disclaimer
                                    String disclaimer = null;

                                    boolean anyFolderHasAValue = false;

                                    String parentFolderPath = objectTopNode.getParent().getPath();

                                    while (!parentFolderPath.equals("")) {
                                        Resource parentFolderNodeResource = workflowResourceResolver.getResource(parentFolderPath);

                                        if (null != parentFolderNodeResource) {
                                            if (parentFolderNodeResource.getResourceType().equals(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                                                    || parentFolderNodeResource.getResourceType().equals(JcrResourceConstants.NT_SLING_FOLDER)) {

                                                Resource parentFolderMetadataNodeResource = workflowResourceResolver.getResource(parentFolderPath + "/" + CAFConstants.JCR_CONTENT_METADATA);
                                                if (null != parentFolderMetadataNodeResource) {
                                                    Node folderMetadataNode = parentFolderMetadataNodeResource.adaptTo(Node.class);

                                                    TAGVALUE tagValue;
                                                    STRINGVALUE stringValue;

                                                    if (doMainMetadata) {
                                                        // ------ main metadata tag values (and rsg array)

                                                        // studio tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_STUDIO, studioTag, folderMetadataNode, anyFolderHasAValue);
                                                        studioTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // ip family tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_IPFAMILY, ipFamilyTag, folderMetadataNode, anyFolderHasAValue);
                                                        ipFamilyTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // property tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_PROPERTY, propertyTag, folderMetadataNode, anyFolderHasAValue);
                                                        propertyTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // content engine tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_CONTENTENGINE, contentEngineTag, folderMetadataNode, anyFolderHasAValue);
                                                        contentEngineTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // asset type tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_ASSET_TYPE, assetTypeTag, folderMetadataNode, anyFolderHasAValue);
                                                        assetTypeTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // country tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_REGIONS_COUNTRIES, countryTag, folderMetadataNode, anyFolderHasAValue);
                                                        countryTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // category tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_CATEGORY, categoryTag, folderMetadataNode, anyFolderHasAValue);
                                                        categoryTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // event type tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_EVENTTYPE, eventTypeTag, folderMetadataNode, anyFolderHasAValue);
                                                        eventTypeTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // character tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_CHARACTER, characterTag, folderMetadataNode, anyFolderHasAValue);
                                                        characterTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // talent tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_TALENT, talentTag, folderMetadataNode, anyFolderHasAValue);
                                                        talentTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // partner tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_PARTNER, partnerTag, folderMetadataNode, anyFolderHasAValue);
                                                        partnerTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // restrictions tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_RESTRICTIONS, restrictionsTag, folderMetadataNode, anyFolderHasAValue);
                                                        restrictionsTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // on shelf year tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_ONSHELFYEAR, onShelfYearTag, folderMetadataNode, anyFolderHasAValue);
                                                        onShelfYearTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // season type tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_SEASONTYPE, seasontypeTag, folderMetadataNode, anyFolderHasAValue);
                                                        seasontypeTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // year tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_YEAR, yearTag, folderMetadataNode, anyFolderHasAValue);
                                                        yearTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // rsg property ids
                                                        tagValue = getTagValuesFromFolders(CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY, rsgPropertyIds, folderMetadataNode, anyFolderHasAValue);
                                                        rsgPropertyIds = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // parks tags and keywords array - event
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_EVENTS, eventTag, folderMetadataNode, anyFolderHasAValue);
                                                        eventTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // parks park tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_PARK, parkTag, folderMetadataNode, anyFolderHasAValue);
                                                        parkTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // parks hotel tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_HOTEL, hotelTag, folderMetadataNode, anyFolderHasAValue);
                                                        hotelTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // parks resort tag
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_RESORT, resortTag, folderMetadataNode, anyFolderHasAValue);
                                                        resortTag = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // keywords array
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_KEYWORDS, keywordsArray, folderMetadataNode, anyFolderHasAValue);
                                                        keywordsArray = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // ------ end main metadata tags (and rsg + keywords array)


                                                        // ------ string values

                                                        // description
                                                        stringValue = getStringValueFromFolders(DamConstants.DC_DESCRIPTION, description, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        description = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // related guide
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_RELATEDGUIDE, relatedGuide, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        relatedGuide = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // disclaimer
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_DISCLAIMER, disclaimer, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        disclaimer = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // caf asset state
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_ASSET_STATE, assetState, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        assetState = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // ------ end strings


                                                        // ------ date values

                                                        DATEVALUE dateValue;

                                                        // embargo end date pod
                                                        dateValue = getDateValueFromFolders(CAFConstants.CAF_PROPERTY_EMBARGOEND_POD, embargoEndDatePoD, folderMetadataNode, anyFolderHasAValue);
                                                        embargoEndDatePoD = dateValue.FolderDateValue;
                                                        anyFolderHasAValue = dateValue.AnyFolderHasAValue;

                                                        // embargo end date
                                                        dateValue = getDateValueFromFolders(CAFConstants.CAF_PROPERTY_EMBARGOEND, embargoEndDate, folderMetadataNode, anyFolderHasAValue);
                                                        embargoEndDate = dateValue.FolderDateValue;
                                                        anyFolderHasAValue = dateValue.AnyFolderHasAValue;

                                                        // ------ end date values
                                                    }

                                                    if (doWatermarkingMetadata) {
                                                        // ------ tab 3 watermarking values

                                                        /* Watermarking fields */
                                                        // watermark page level
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL, wmPageLevel, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmPageLevel = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // watermark image level
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL, wmImageLevel, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmImageLevel = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // watermark image level file types array
                                                        tagValue = getTagValuesFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL_FILETYPES, wmImageLevelFileTypes, folderMetadataNode, anyFolderHasAValue);
                                                        wmImageLevelFileTypes = tagValue.FolderTagValue;
                                                        anyFolderHasAValue = tagValue.AnyFolderHasAValue;

                                                        // watermark formatting text
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_TEXT, wmFormattingText, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmFormattingText = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // watermark formatting style / position
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_STYLE, wmFormattingPosition, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmFormattingPosition = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // watermark formatting weight
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_WEIGHT, wmFormattingWeight, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmFormattingWeight = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;

                                                        // watermark formatting font style
                                                        stringValue = getStringValueFromFolders(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_FONT_STYLE, wmFormattingFontStyle, folderMetadataNode, anyFolderHasAValue, rootFolderMetadataNode);
                                                        wmFormattingFontStyle = stringValue.FolderStringValue;
                                                        anyFolderHasAValue = stringValue.AnyFolderHasAValue;
                                                    }
                                                }
                                            }

                                            Resource parentNodeResource = parentFolderNodeResource.getParent();
                                            if (null == parentNodeResource || parentNodeResource.getPath().equals(CAFConstants.CAF_DAM_ROOT)) {
                                                parentFolderPath = "";
                                            } else {
                                                parentFolderPath = parentNodeResource.getPath();
                                            }
                                        }
                                    }

                                    boolean anyUpdateToMake = false;

                                    List<String> listForLog = new ArrayList<>();
                                    if (anyFolderHasAValue) {

                                        TAGVALUE tagValue;
                                        STRINGVALUE stringValue;

                                        if (doMainMetadata) {
                                            // ----- tags (and rsg array)

                                            // studio tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_STUDIO, studioTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // ip family tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_IPFAMILY, ipFamilyTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // property tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_PROPERTY, propertyTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // content engine tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_CONTENTENGINE, contentEngineTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // asset type tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_ASSET_TYPE, assetTypeTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // country tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_REGIONS_COUNTRIES, countryTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // category tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_CATEGORY, categoryTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // event type tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_EVENTTYPE, eventTypeTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // character tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_CHARACTER, characterTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // talent tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_TALENT, talentTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // partner tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_PARTNER, partnerTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // restriction tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_RESTRICTIONS, restrictionsTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // on shelf year tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_ONSHELFYEAR, onShelfYearTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // season type tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_SEASONTYPE, seasontypeTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // year tag
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_YEAR, yearTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // rsg property ids
                                            // FORCE VALUE, never append
                                            tagValue = setTagValuesOnAsset(CAFConstants.RSG_AEM_FOLDER_ID_PROPERTY, rsgPropertyIds, metadataNode, listForLog, anyUpdateToMake, true);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // parks - event
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_EVENTS, eventTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // parks - park
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_PARK, parkTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // parks - hotel
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_HOTEL, hotelTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // parks - resort
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_RESORT, resortTag, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // parks - keywords
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_KEYWORDS, keywordsArray, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // ----- end tags (and rsg and keywords arrays)


                                            // ----- strings

                                            // description (do not force during propagation)
                                            stringValue = setStringValueOnAsset(DamConstants.DC_DESCRIPTION, description, metadataNode, listForLog, anyUpdateToMake, false);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // related guide
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_RELATEDGUIDE, relatedGuide, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // disclaimer
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_DISCLAIMER, disclaimer, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // asset state
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_ASSET_STATE, assetState, metadataNode, listForLog, anyUpdateToMake, pullFolderMetadataConfig.isOverwrite_existing_asset_state());
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // ------ end string values

                                            // ------ date values
                                            DATEVALUE dateValue;

                                            // embargo end pod date
                                            dateValue = setDateValueOnAsset(CAFConstants.CAF_PROPERTY_EMBARGOEND_POD, embargoEndDatePoD, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = dateValue.MetadataNode;
                                            listForLog = dateValue.ListForLog;
                                            anyUpdateToMake = dateValue.AnyUpdateToMake;

                                            // embargo end date
                                            dateValue = setDateValueOnAsset(CAFConstants.CAF_PROPERTY_EMBARGOEND, embargoEndDate, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = dateValue.MetadataNode; //NOSONAR
                                            listForLog = dateValue.ListForLog;
                                            anyUpdateToMake = dateValue.AnyUpdateToMake;
                                            // ------ end date values
                                        }

                                        if (doWatermarkingMetadata) {
                                            // Watermarking fields */
                                            // watermark page level
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_PAGELEVEL, wmPageLevel, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // watermark image level
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL, wmImageLevel, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // watermark image level file types
                                            tagValue = setTagValuesOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_IMAGELEVEL_FILETYPES, wmImageLevelFileTypes, metadataNode, listForLog, anyUpdateToMake);
                                            metadataNode = tagValue.MetadataNode;
                                            listForLog = tagValue.ListForLog;
                                            anyUpdateToMake = tagValue.AnyUpdateToMake;

                                            // watermark formatting text
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_TEXT, wmFormattingText, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // watermark formatting position
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_STYLE, wmFormattingPosition, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // watermark formatting weight
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_WEIGHT, wmFormattingWeight, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;

                                            // watermark formatting font style
                                            stringValue = setStringValueOnAsset(CAFConstants.CAF_PROPERTY_WATERMARK_FORMATTING_FONT_STYLE, wmFormattingFontStyle, metadataNode, listForLog, anyUpdateToMake, forceFoldersValues);
                                            metadataNode = stringValue.MetadataNode;
                                            listForLog = stringValue.ListForLog;
                                            anyUpdateToMake = stringValue.AnyUpdateToMake;
                                        }

                                        // end watermarking

                                        if (anyUpdateToMake) {
                                            workItem.getWorkflowData().getMetaDataMap().put(CAFConstants.CAF_WORKFLOW_VARIABLE_METADATA_UPDATED, true);
                                            if (objectTopNode.isNodeType(DamConstants.NT_DAM_ASSET)) {
                                                workItem.getWorkflowData().getMetaDataMap().put(CAFConstants.CAF_WORKFLOW_VARIABLE_DO_XMP, true);
                                            }
                                            logger.debug("properties being updated: {}", listForLog);
                                        }
                                    }

                                    // kick off propagation job if propagation values are set
                                    if (objectTopNode.isNodeType(JcrResourceConstants.NT_SLING_ORDERED_FOLDER)
                                            || objectTopNode.isNodeType(JcrResourceConstants.NT_SLING_FOLDER)) {
                                        startPropagationJobIfNeeded(metadataNode);
                                    }
                                }
                            }
                        }
                    }

                    logger.debug("exiting for {}", itemPath);

                }
            } catch (RepositoryException e) {
                logger.error("error processing " + itemPath, e);
                workflowSession.terminateWorkflow(workflow);
            }
        }
    }

    private void startPropagationJobIfNeeded(Node folderNode) throws RepositoryException {
        boolean doMainPropagation = false;
        boolean doWatermarkingPropagation = false;

        if (folderNode.hasProperty(CAFConstants.CAF_PROPERTY_PROPAGATE_CAF_TAGS)) {
            Property property = folderNode.getProperty(CAFConstants.CAF_PROPERTY_PROPAGATE_CAF_TAGS);
            String str = CAFUtils.getPropertyValueAsString(property);
            if (!StringUtils.isEmpty(str)) {
                doMainPropagation = str.equalsIgnoreCase("true");
            }
        }

        if (folderNode.hasProperty(CAFConstants.CAF_PROPERTY_PROPAGATE_WATERMARKING_PROFILE)) {
            Property property = folderNode.getProperty(CAFConstants.CAF_PROPERTY_PROPAGATE_WATERMARKING_PROFILE);
            String str = CAFUtils.getPropertyValueAsString(property);
            if (!StringUtils.isEmpty(str)) {
                doWatermarkingPropagation = str.equalsIgnoreCase("true");
            }
        }

        if (doMainPropagation || doWatermarkingPropagation) {
            Map<String, Object> message = new HashMap<>();
            message.put(CAFConstants.FOLDER_METADATA_PROPAGATION_ROOTPATH, folderNode.getParent().getParent().getPath());

            jobManager.addJob(CAFConstants.TOPIC_FOLDER_METADATA_PROPAGATION, message);
        }

    }
    private void ensureMetadataSchemas(Node jcrcontentNode, String itemPath) throws RepositoryException {
        String folderMetadataSchema = null;
        String assetsMetadataSchema = null;

        if (jcrcontentNode.hasProperty(CAFConstants.FOLDER_SCHEMA)) {
            folderMetadataSchema = jcrcontentNode.getProperty(CAFConstants.FOLDER_SCHEMA).getString();
        }
        if (jcrcontentNode.hasProperty(CAFConstants.ASSETS_SCHEMA)) {
            assetsMetadataSchema = jcrcontentNode.getProperty(CAFConstants.ASSETS_SCHEMA).getString();
        }

        // parks folders
        if (itemPath.startsWith(CAFConstants.CAF_DAM_ROOT + "/en/parks")) {
            // folder metadata schema needs to be applied to every folder
            if (StringUtils.isEmpty(folderMetadataSchema) || !folderMetadataSchema.equals(CAFConstants.PARKS_FOLDER_SCHEMA_PATH)) {
                logger.info("applying parks folder schema for {}", jcrcontentNode.getPath());
                jcrcontentNode.setProperty(CAFConstants.FOLDER_SCHEMA, CAFConstants.PARKS_FOLDER_SCHEMA_PATH);
            }

            // assets metadata schema gets inherited. ensure it's set on parks root and ensure it's null on child folders
            if (itemPath.equals(CAFConstants.CAF_DAM_ROOT + "/en/parks")) {
                if (StringUtils.isEmpty(assetsMetadataSchema) || !assetsMetadataSchema.equals(CAFConstants.PARKS_ASSETS_SCHEMA_PATH)) {
                    logger.info("applying parks assets metadata schema for {}", jcrcontentNode.getPath());
                    jcrcontentNode.setProperty(CAFConstants.ASSETS_SCHEMA, CAFConstants.PARKS_ASSETS_SCHEMA_PATH);
                }
            }
            else {
                if (!StringUtils.isEmpty(assetsMetadataSchema)) {
                    logger.info("nullifying parks assets metadata schema for {}", jcrcontentNode.getPath());
                    jcrcontentNode.setProperty(CAFConstants.ASSETS_SCHEMA, (Value) null);
                }
            }
        }

        // all non-parks folders
        else {
            // folder metadata schema needs to be applied to every folder
            if (StringUtils.isEmpty(folderMetadataSchema) || !folderMetadataSchema.equals(CAFConstants.CAF_FOLDER_SCHEMA_PATH)) {
                logger.info("applying caf folder schema for {}", jcrcontentNode.getPath());
                jcrcontentNode.setProperty(CAFConstants.FOLDER_SCHEMA, CAFConstants.CAF_FOLDER_SCHEMA_PATH);
            }

            // assets metadata schema gets inherited. ensure it's set on parks root and ensure it's null on child folders
            if (itemPath.equals(CAFConstants.CAF_DAM_ROOT)) {
                if (StringUtils.isEmpty(assetsMetadataSchema) || !assetsMetadataSchema.equals(CAFConstants.CAF_ASSETS_SCHEMA_PATH)) {
                    logger.info("applying caf assets metadata schema for {}", jcrcontentNode.getPath());
                    jcrcontentNode.setProperty(CAFConstants.ASSETS_SCHEMA, CAFConstants.CAF_ASSETS_SCHEMA_PATH);
                }
            }
            else {
                if (!StringUtils.isEmpty(assetsMetadataSchema)) {
                    logger.info("nullifying caf assets metadata schema for {}", jcrcontentNode.getPath());
                    jcrcontentNode.setProperty(CAFConstants.ASSETS_SCHEMA, (Value) null);
                }
            }
        }

    }

    private TAGVALUE getTagValuesFromFolders(String propertyName, Value[] folderTagValue, Node folderMetadataNode, boolean anyFolderHasAValue) throws RepositoryException {
        TAGVALUE tagValue = new TAGVALUE();

        tagValue.FolderTagValue = folderTagValue;
        tagValue.AnyFolderHasAValue = anyFolderHasAValue;

        if (null == tagValue.FolderTagValue) {
            try {
                Value[] _iteratedFolderTagValue = null;
                if (folderMetadataNode.hasProperty(propertyName)) {
                    Property property = folderMetadataNode.getProperty(propertyName);
                    if (property.isMultiple()) {
                        _iteratedFolderTagValue = property.getValues();
                    } else {
                        _iteratedFolderTagValue = new Value[]{property.getValue()};
                    }
                    if (null != _iteratedFolderTagValue) {
                        tagValue.FolderTagValue = _iteratedFolderTagValue;
                        tagValue.AnyFolderHasAValue = true;
                    }
                }
            } catch (RepositoryException e) {
                logger.trace("error finding {}, ignoring", propertyName);
            }
        }

        return tagValue;
    }

    private STRINGVALUE getStringValueFromFolders(String propertyName, String folderStringValue, Node folderMetadataNode, boolean anyFolderHasAValue, Node rootFolderMetadataNode) throws RepositoryException {
        STRINGVALUE stringValue = new STRINGVALUE();

        stringValue.FolderStringValue = folderStringValue;
        stringValue.AnyFolderHasAValue = anyFolderHasAValue;

        if (null != rootFolderMetadataNode) {
            if (rootFolderMetadataNode.hasProperty(propertyName)) {
                String value = rootFolderMetadataNode.getProperty(propertyName).getString();
                if (!value.equals(folderStringValue)) {
                    stringValue.FolderStringValue = value;
                    stringValue.AnyFolderHasAValue = true;
                }

                return stringValue;
            }
        }

        if (StringUtils.isEmpty(folderStringValue)) {
            try {
                String _iteratedFolderStringValue = null;
                if (folderMetadataNode.hasProperty(propertyName)) {
                    Property property = folderMetadataNode.getProperty(propertyName);
                    _iteratedFolderStringValue = property.getString();
                    if (!StringUtils.isEmpty(_iteratedFolderStringValue)) {
                        stringValue.FolderStringValue = _iteratedFolderStringValue;
                        stringValue.AnyFolderHasAValue = true;
                    }
                }
            } catch (RepositoryException e) {
                logger.trace("error finding {}, ignoring", propertyName);
            }
        }

        return stringValue;
    }

    private DATEVALUE getDateValueFromFolders(String propertyName, Calendar folderDateValue, Node folderMetadataNode, boolean anyFolderHasAValue) throws RepositoryException {
        DATEVALUE dateValue = new DATEVALUE();

        dateValue.FolderDateValue = folderDateValue;
        dateValue.AnyFolderHasAValue = anyFolderHasAValue;

        if (null == folderDateValue) {
            try {
                Calendar _iteratedFolderDateValue = null;
                if (folderMetadataNode.hasProperty(propertyName)) {
                    Property property = folderMetadataNode.getProperty(propertyName);
                    _iteratedFolderDateValue = property.getDate();
                    if (null != _iteratedFolderDateValue) {
                        dateValue.FolderDateValue = _iteratedFolderDateValue;
                        dateValue.AnyFolderHasAValue = true;
                    }
                }
            } catch (RepositoryException e) {
                logger.trace("error finding {}, ignoring", propertyName);
            }
        }

        return dateValue;
    }

    private TAGVALUE setTagValuesOnAsset(String propertyName, Value[] folderTagValues, Node assetMetadataNode, List<String> listForLog, boolean anyUpdateToMake) throws RepositoryException {
        return setTagValuesOnAsset(propertyName, folderTagValues, assetMetadataNode, listForLog, anyUpdateToMake, false);
    }

    private TAGVALUE setTagValuesOnAsset(String propertyName, Value[] folderTagValues, Node assetMetadataNode, List<String> listForLog, boolean anyUpdateToMake, boolean forceFromFolders) throws RepositoryException {
        TAGVALUE tagValue = new TAGVALUE();

        tagValue.AnyUpdateToMake = anyUpdateToMake;
        tagValue.MetadataNode = assetMetadataNode;
        tagValue.ListForLog = listForLog;

        if (null != folderTagValues) {
            Value[] currentAssetValues = null;
            if (assetMetadataNode.hasProperty(propertyName)) {
                Property nodeProperty = assetMetadataNode.getProperty(propertyName);
                if (nodeProperty.isMultiple()) {
                    currentAssetValues = nodeProperty.getValues();
                } else {
                    currentAssetValues = new Value[]{nodeProperty.getValue()};
                }
            }

            // if the asset has no values, or has different values, apply the values from the folder overwriting any existing on the asset for this tag property
            if (null == currentAssetValues
                    || (!CAFUtils.valueArraysHaveSameItems(currentAssetValues, folderTagValues, false)
                    && (forceFromFolders || !pullFolderMetadataConfig.isAppend_tags_mode()))) {

                tagValue.MetadataNode.setProperty(propertyName, folderTagValues);
                tagValue.ListForLog.add(propertyName);
                tagValue.AnyUpdateToMake = true;

            } else if (!CAFUtils.valueArraysHaveSameItems(currentAssetValues, folderTagValues, true) && pullFolderMetadataConfig.isAppend_tags_mode()) {

                tagValue.ListForLog.add(propertyName);
                tagValue.AnyUpdateToMake = true;

                // merge values from folder with those already on asset
                HashSet<String> hashCurrentValues = new HashSet<>();
                for (Value assetValue : currentAssetValues) {
                    hashCurrentValues.add(assetValue.getString());
                }

                for (Value folderValue : folderTagValues) {
                    boolean folderTagNotInAssetTags = true;

                    for (Value assetValue : currentAssetValues) {
                        if (folderValue == assetValue) {
                            folderTagNotInAssetTags = false;
                            break;
                        }
                    }

                    if (folderTagNotInAssetTags) {
                        // append tag to set of current tags
                        hashCurrentValues.add(folderValue.getString());
                    }
                }

                String[] values = hashCurrentValues.toArray(new String[0]);
                tagValue.MetadataNode.setProperty(propertyName, values);

            }
        }

        return tagValue;
    }

    private STRINGVALUE setStringValueOnAsset(String propertyName, String folderStringValue, Node metadataNode, List<String> listForLog, boolean anyUpdateToMake) throws RepositoryException {
        return setStringValueOnAsset(propertyName, folderStringValue, metadataNode, listForLog, anyUpdateToMake, false);
    }

    private STRINGVALUE setStringValueOnAsset(String propertyName, String folderStringValue, Node metadataNode, List<String> listForLog, boolean anyUpdateToMake, boolean forceFoldersValue) throws RepositoryException {
        STRINGVALUE stringValue = new STRINGVALUE();

        stringValue.AnyUpdateToMake = anyUpdateToMake;
        stringValue.MetadataNode = metadataNode;
        stringValue.ListForLog = listForLog;

        String currentAssetValue = null;
        if (metadataNode.hasProperty(propertyName)) {
            Property nodeProperty = metadataNode.getProperty(propertyName);
            currentAssetValue = nodeProperty.getString();
        }

        if ((null == folderStringValue) // no value from folders to apply
                || (!forceFoldersValue && !StringUtils.isEmpty(currentAssetValue)) // current value exists on item, and not forcing from folders
                || (forceFoldersValue && !StringUtils.isEmpty(currentAssetValue) // folders value exists, and forcing...
                && folderStringValue.equals(currentAssetValue))) { //...make sure item value is not already the same as folders value.
            return stringValue;
        }

        stringValue.MetadataNode.setProperty(propertyName, folderStringValue);
        stringValue.ListForLog.add(propertyName);
        stringValue.AnyUpdateToMake = true;

        return stringValue;
    }

    private DATEVALUE setDateValueOnAsset(String propertyName, Calendar folderDateValue, Node metadataNode, List<String> listForLog, boolean anyUpdateToMake) throws RepositoryException {
        return setDateValueOnAsset(propertyName, folderDateValue, metadataNode, listForLog, anyUpdateToMake, false);
    }

    private DATEVALUE setDateValueOnAsset(String propertyName, Calendar folderDateValue, Node metadataNode, List<String> listForLog, boolean anyUpdateToMake, boolean forceFoldersValue) throws RepositoryException {
        DATEVALUE dateValue = new DATEVALUE();

        dateValue.AnyUpdateToMake = anyUpdateToMake;
        dateValue.MetadataNode = metadataNode;
        dateValue.ListForLog = listForLog;

        Calendar currentAssetValue = null;
        if (metadataNode.hasProperty(propertyName)) {
            Property nodeProperty = metadataNode.getProperty(propertyName);
            currentAssetValue = nodeProperty.getDate();
        }

        // folders value exists, and forcing...
        if ((null == folderDateValue) // no value from folders to apply
                || (!forceFoldersValue && null != currentAssetValue) // current value exists on item, and not forcing from folders
                || (forceFoldersValue && null != currentAssetValue
                && folderDateValue.equals(currentAssetValue))) { //...forcing from folders but value is already the same
            return dateValue;
        }

        dateValue.MetadataNode.setProperty(propertyName, folderDateValue);
        dateValue.ListForLog.add(propertyName);
        dateValue.AnyUpdateToMake = true;

        return dateValue;
    }

    private static class TAGVALUE {
        Node MetadataNode;
        List<String> ListForLog;
        boolean AnyUpdateToMake;
        Value[] FolderTagValue;
        boolean AnyFolderHasAValue;
    }

    private static class STRINGVALUE {
        Node MetadataNode;
        List<String> ListForLog;
        boolean AnyUpdateToMake;
        String FolderStringValue;
        boolean AnyFolderHasAValue;
    }

    private static class DATEVALUE {
        Node MetadataNode;
        List<String> ListForLog;
        boolean AnyUpdateToMake;
        Calendar FolderDateValue;
        boolean AnyFolderHasAValue;
    }
}