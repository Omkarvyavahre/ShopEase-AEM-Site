package com.nbc.ubd.caf.core.schedulers;

import com.nbc.ubd.caf.core.config.RSGJobSchedulerConfig;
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
public class RSGJobScheduler {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient JobManager jobManager;

    @Activate
    @Modified
    protected void activate(final RSGJobSchedulerConfig.Cfg config) {
        removeScheduler();
        startScheduledJob(config);
    }

    @Deactivate
    protected void deactivate(final RSGJobSchedulerConfig.Cfg config) {
        //do nothing.
    }

    /**
     * Remove a scheduler based on the job topic
     */
    private void removeScheduler() {

        Collection<ScheduledJobInfo> scheduledJobInfos = jobManager.getScheduledJobs(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC, 0, null);
        for (ScheduledJobInfo scheduledJobInfo : scheduledJobInfos) {
            scheduledJobInfo.unschedule();
        }
    }

    private void startScheduledJob(final RSGJobSchedulerConfig.Cfg config) {

        // convert pst hour to gmt
        int hour = config.pst_hour();
        ZoneId pstTimeZone = ZoneId.of(CAFConstants.PST_TIMEZONE);
        LocalDate now = LocalDate.now();
        ZonedDateTime z = ZonedDateTime.of(now.getYear(), now.getMonthValue(), now.getDayOfMonth(), hour, 0, 0, 0, pstTimeZone);
        hour = z.toOffsetDateTime().atZoneSameInstant(ZoneId.systemDefault()).getHour();

        JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC).schedule();
        scheduleBuilder.daily(hour, config.minute());

        if (scheduleBuilder.add() == null) {
            logger.error("error creating job");
            // something went wrong here, use scheduleBuilder.add(List<String>) instead to get further information about the error
        }

    }
}