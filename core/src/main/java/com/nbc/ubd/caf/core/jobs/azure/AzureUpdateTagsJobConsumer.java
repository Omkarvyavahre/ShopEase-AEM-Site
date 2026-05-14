package com.nbc.ubd.caf.core.jobs.azure;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.AzureTagsUploadService;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.consumer.JobConsumer;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = JobConsumer.class,
        immediate = true, name="CAFAzureUpdateTagsJobConsumer",
        property = {Constants.SERVICE_DESCRIPTION + CAFConstants.EQUALS_TO + "CAF Update Tags in Azure Job Consumer",
                JobConsumer.PROPERTY_TOPICS + CAFConstants.EQUALS_TO + CAFConstants.TOPIC_UPDATE_TAGS_IN_AZURE})
public class AzureUpdateTagsJobConsumer implements JobConsumer {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient AzureTagsUploadService azureTagsUploadService;

    @Override
    public JobResult process(Job job) {

        final String runMode = job.getProperty(CAFConstants.JOB_PROPERTY_RUNMODE, String.class);

        azureTagsUploadService.UpdateTagsInAzure(runMode);

        logger.debug(CAFConstants.LOG_PREFIX_COMPLETED + "update tags in Azure job id {} completed", job.getId());
        return JobResult.OK;
    }
}