package com.nbc.ubd.caf.core.schedulers;

import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.event.jobs.JobBuilder;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.ScheduledJobInfo;
import org.osgi.service.component.annotations.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;

@Component(immediate = true)
public class AzureUploadUGJobScheduler {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient JobManager jobManager;

    @Reference
    private transient AzureFunctionsConfig azureFunctionsConfig;

    @Activate
    @Modified
    protected void activate() {
        removeScheduler();
        startScheduledJob();
    }

    @Deactivate
    protected void deactivate(final AzureFunctionsConfig.Cfg config) {
        //do nothing.
    }

    /**
     * Remove a scheduler based on the job topic
     */
    private void removeScheduler() {

        Collection<ScheduledJobInfo> scheduledJobInfos = jobManager.getScheduledJobs(CAFConstants.TOPIC_UPDATE_UG_IN_AZURE, 0, null);
        for (ScheduledJobInfo scheduledJobInfo : scheduledJobInfos) {
            scheduledJobInfo.unschedule();
        }
    }

    private void startScheduledJob() {
        int interval = azureFunctionsConfig.getAzure_upload_ug_minutes();

        // Generate a cron expression to run the job every `interval` minutes
        String cronExpression = String.format("0 */%d * * * ?", interval);

        JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.TOPIC_UPDATE_UG_IN_AZURE)
                .schedule()
                .cron(cronExpression);

        if (scheduleBuilder.add() == null) {
            logger.error("error creating job");
        }
    }
}