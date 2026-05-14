package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = RequestDownloadServletConfig.class, immediate = true)
@Designate(ocd = RequestDownloadServletConfig.Cfg.class)
public class RequestDownloadServletConfig {

    @ObjectClassDefinition(name = "CAF Request Download Servlet Settings", description = "CAF Request Download Servlet Settings")
    public @interface Cfg {

        String NUMBER_OF_DAYS_FOR_DOWNLOADS_HISTORY = "Number of Days For Downloads History";
        String NUMBER_OF_DAYS_FOR_ADMIN_DOWNLOADS_HISTORY = "Number of Days For Admin Page Downloads History";
        String ALLOW_USER_RETRY_NAME = "Allow User Retries";
        String ALLOW_USER_RETRY_DESCRIPTION = "When enabled, users will be able to click a Retry button for failed downloads from their user downloads page.";
        String ALLOW_ADMIN_RETRY_NAME = "Allow Admin Retries";
        String ALLOW_ADMIN_RETRY_DESCRIPTION = "When enabled, admins will be able to click a Retry button for failed downloads from the admin downloads page.";
        String ENBALE_AUTO_WATERMARKING_RETRIES_NAME = "Enable Auto Retry of Failed/Stalled Watermarking Requests";
        String ENBALE_AUTO_WATERMARKING_RETRIES_DESCRIPTION = "When enabled, failed or stalled watermarking downloads will be resubmitted.";
        String AUTO_RETRY_MINUTES_NAME = "Retries: Minutes Failed or Stalled";
        String AUTO_RETRY_MINUTES_DESCRIPTION = "Number of minutes between retry attempts for a given failed or stalled download.";
        String AUTO_RETRY_JOB_FREQUENCY_MINUTES_NAME = "Retries: Minutes Between Checks";
        String AUTO_RETRY_JOB_FREQUENCY_MINUTES_DESCRIPTION = "Number of minutes between runs of the job that checks for failed or stalled downloads.";
        String AUTO_RETRY_MAX_ATTEMPTS_NAME = "Retries: Max Attempts";
        String AUTO_RETRY_MAX_ATTEMPTS_DESCRIPTION = "Maximim number of times a failed or stalled download will be reprocessed.";
        String PROCESSING_MINUTES_THRESHOLD_NAME = "Processing Minutes Retry Threshold";
        String PROCESSING_MINUTES_THRESHOLD_DESCRIPTION = "Number of minutes before a download request is considered stalled / failed.";

        @AttributeDefinition(name = NUMBER_OF_DAYS_FOR_DOWNLOADS_HISTORY, description = NUMBER_OF_DAYS_FOR_DOWNLOADS_HISTORY, type = AttributeType.INTEGER)
        int number_of_days_for_downloads_history() default 3;

        @AttributeDefinition(name = NUMBER_OF_DAYS_FOR_ADMIN_DOWNLOADS_HISTORY, description = NUMBER_OF_DAYS_FOR_ADMIN_DOWNLOADS_HISTORY, type = AttributeType.INTEGER)
        int number_of_days_for_admin_downloads_history() default 7;

        @AttributeDefinition(name = ALLOW_USER_RETRY_NAME, description = ALLOW_USER_RETRY_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean allow_user_retry() default false;

        @AttributeDefinition(name = ALLOW_ADMIN_RETRY_NAME, description = ALLOW_ADMIN_RETRY_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean allow_admin_retry() default false;

        @AttributeDefinition(name = ENBALE_AUTO_WATERMARKING_RETRIES_NAME, description = ENBALE_AUTO_WATERMARKING_RETRIES_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean enable_watermarking_retries() default false;

        @AttributeDefinition(name = AUTO_RETRY_MINUTES_NAME, description = AUTO_RETRY_MINUTES_DESCRIPTION, type = AttributeType.INTEGER)
        int auto_retry_minutes() default 90;

        @AttributeDefinition(name = AUTO_RETRY_JOB_FREQUENCY_MINUTES_NAME, description = AUTO_RETRY_JOB_FREQUENCY_MINUTES_DESCRIPTION, type = AttributeType.INTEGER)
        int auto_retry_job_minutes() default 15;

        @AttributeDefinition(name = AUTO_RETRY_MAX_ATTEMPTS_NAME, description = AUTO_RETRY_MAX_ATTEMPTS_DESCRIPTION, type = AttributeType.INTEGER)
        int auto_retry_max_attempts() default 5;

        @AttributeDefinition(name = PROCESSING_MINUTES_THRESHOLD_NAME, description = PROCESSING_MINUTES_THRESHOLD_DESCRIPTION, type = AttributeType.INTEGER)
        int processing_minutes_retry_threshold() default 60;
    }

    private int number_of_days_for_downloads_history;
    private int number_of_days_for_admin_downloads_history;
    private boolean allow_user_retry;
    private boolean allow_admin_retry;
    private boolean enable_watermarking_retries;
    private int auto_retry_minutes;
    private int auto_retry_job_minutes;
    private int auto_retry_max_attempts;
    private int processing_minutes_retry_threshold;

    @Activate
    protected void activate(final RequestDownloadServletConfig.Cfg cfg) {
        this.number_of_days_for_downloads_history = cfg.number_of_days_for_downloads_history();
        this.number_of_days_for_admin_downloads_history = cfg.number_of_days_for_admin_downloads_history();
        this.allow_user_retry = cfg.allow_user_retry();
        this.allow_admin_retry = cfg.allow_admin_retry();
        this.enable_watermarking_retries = cfg.enable_watermarking_retries();
        this.auto_retry_minutes = cfg.auto_retry_minutes();
        this.auto_retry_job_minutes = cfg.auto_retry_job_minutes();
        this.auto_retry_max_attempts = cfg.auto_retry_max_attempts();
        this.processing_minutes_retry_threshold = cfg.processing_minutes_retry_threshold();
    }

}