package com.nbc.ubd.caf.core.schedulers;

import com.nbc.ubd.caf.core.config.RequestDownloadServletConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.event.jobs.JobBuilder;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.ScheduledJobInfo;
import org.osgi.service.component.annotations.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;

@Component(immediate = true)
public class WatermarkedDownloadsRetryScheduler {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient JobManager jobManager;

    @Reference
    private transient RequestDownloadServletConfig requestDownloadServletConfig;

    @Activate
    @Modified
    protected void activate() {
        removeScheduler();
        startScheduledJob();
    }

    @Deactivate
    protected void deactivate(final RequestDownloadServletConfig.Cfg config) {
        //do nothing.
    }

    /**
     * Remove a scheduler based on the job topic
     */
    private void removeScheduler() {

        Collection<ScheduledJobInfo> scheduledJobInfos = jobManager.getScheduledJobs(CAFConstants.TOPIC_DOWNLOADS_WATERMARKING_AUTO_RETRY, 0, null);
        for (ScheduledJobInfo scheduledJobInfo : scheduledJobInfos) {
            scheduledJobInfo.unschedule();
        }
    }

    private void startScheduledJob() {
        if (requestDownloadServletConfig.isEnable_watermarking_retries()) {
            int interval = requestDownloadServletConfig.getAuto_retry_job_minutes();

            // Generate a cron expression to run the job every `interval` minutes
            String cronExpression = String.format("0 */%d * * * ?", interval);

            JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.TOPIC_DOWNLOADS_WATERMARKING_AUTO_RETRY)
                    .schedule()
                    .cron(cronExpression);

            if (scheduleBuilder.add() == null) {
                logger.error("Error creating job");
            } else {
                logger.info("Scheduled job to run every {} minutes using cron expression: {}", interval, cronExpression);
            }
        }
    }
}