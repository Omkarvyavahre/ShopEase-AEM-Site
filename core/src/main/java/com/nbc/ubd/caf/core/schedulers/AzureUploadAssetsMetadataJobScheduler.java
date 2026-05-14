package com.nbc.ubd.caf.core.schedulers;

import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.event.jobs.JobBuilder;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.ScheduledJobInfo;
import org.osgi.service.component.annotations.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;

@Component(immediate = true)
public class AzureUploadAssetsMetadataJobScheduler {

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

        Collection<ScheduledJobInfo> scheduledJobInfos = jobManager.getScheduledJobs(CAFConstants.TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE, 0, null);
        for (ScheduledJobInfo scheduledJobInfo : scheduledJobInfos) {
            scheduledJobInfo.unschedule();
        }
    }

    private void startScheduledJob() {

       /* // convert pst hour to gmt
        int hour = azureFunctionsConfig.pst_hour();
        ZoneId pstTimeZone = ZoneId.of(CAFConstants.PST_TIMEZONE);
        LocalDate now = LocalDate.now();
        ZonedDateTime z = ZonedDateTime.of(now.getYear(), now.getMonthValue(), now.getDayOfMonth(), hour, 0, 0, 0, pstTimeZone);
        hour = z.toOffsetDateTime().atZoneSameInstant(ZoneId.systemDefault()).getHour();

        JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE).schedule();
        scheduleBuilder.daily(hour, azureFunctionsConfig.minute());
*/
        int interval = azureFunctionsConfig.getAzure_upload_assets_metadata_minutes();

        // Generate a cron expression to run the job every `interval` minutes
        String cronExpression = String.format("0 */%d * * * ?", interval);

        JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.TOPIC_UPDATE_ASSETS_METADATA_IN_AZURE)
                .schedule()
                .cron(cronExpression);

        if (scheduleBuilder.add() == null) {
            logger.error("error creating job");
        }
    }
}