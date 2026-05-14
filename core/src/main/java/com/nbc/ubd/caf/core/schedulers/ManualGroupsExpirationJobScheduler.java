package com.nbc.ubd.caf.core.schedulers;

import com.nbc.ubd.caf.core.config.GroupMembershipExpirationsConfig;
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
public class ManualGroupsExpirationJobScheduler {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Reference
    private transient JobManager jobManager;

    @Activate
    @Modified
    protected void activate(final GroupMembershipExpirationsConfig.Cfg config) {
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

        Collection<ScheduledJobInfo> scheduledJobInfos = jobManager.getScheduledJobs(CAFConstants.TOPIC_MANUAL_GROUPS_EXPIRATION, 0, null);
        for (ScheduledJobInfo scheduledJobInfo : scheduledJobInfos) {
            scheduledJobInfo.unschedule();
        }
    }

    private void startScheduledJob(final GroupMembershipExpirationsConfig.Cfg config) {

        // convert pst hour to gmt
        int hour = config.pst_hour();
        ZoneId pstTimeZone = ZoneId.of(CAFConstants.PST_TIMEZONE);
        LocalDate now = LocalDate.now();
        ZonedDateTime z = ZonedDateTime.of(now.getYear(), now.getMonthValue(), now.getDayOfMonth(), hour, 0, 0, 0, pstTimeZone);
        hour = z.toOffsetDateTime().atZoneSameInstant(ZoneId.systemDefault()).getHour();

        JobBuilder.ScheduleBuilder scheduleBuilder = jobManager.createJob(CAFConstants.TOPIC_MANUAL_GROUPS_EXPIRATION).schedule();
        scheduleBuilder.daily(hour, config.minute());

        if (scheduleBuilder.add() == null) {
            logger.error("error creating job");
        }

    }
}