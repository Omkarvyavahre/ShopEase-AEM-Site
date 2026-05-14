package com.nbc.ubd.caf.core.jobs;

import com.day.cq.commons.Externalizer;
import com.nbc.ubd.caf.core.config.AuthorConnectionConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = JobConsumer.class,
        immediate = true, name="CAF_Add_Audit_Entries_From_Publish_To_Author_Consumer_Job",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Add Audit Entries From Publish To Author Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_AUDIT_ENTRIES_PUBLISH_TO_AUTHOR})
public class AddAuditEntriesFromPublishToAuthorConsumerJob implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient AuthorConnectionConfig authorConnectionConfig;

    @Reference
    private transient Externalizer externalizer;

    @Override
    public JobResult process(Job job) {

        String[] assetPaths = job.getProperty(CAFConstants.MULTI_ASSET_PATHS, String[].class);
        String userId = job.getProperty(CAFConstants.USER_ID, String.class);

        try (ResourceResolver serviceResourceResolver = CAFUtils.getServiceResourceResolver(CAFConstants.SUBSERVICE_READ)) {
            CAFUtils.addAuditEntriesFromPublishToAuthorForDownload(userId, assetPaths, CAFConstants.ASSET_DOWNLOADED, authorConnectionConfig.getAuthor_servlet_u(), authorConnectionConfig.getAuthor_servlet_p(), externalizer, serviceResourceResolver);
        }

        return JobResult.OK;
    }
}