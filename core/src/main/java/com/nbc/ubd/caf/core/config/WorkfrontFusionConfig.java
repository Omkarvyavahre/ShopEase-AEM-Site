package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = WorkfrontFusionConfig.class, immediate = true)
@Designate(ocd = WorkfrontFusionConfig.Cfg.class)
public class WorkfrontFusionConfig {

    @ObjectClassDefinition(name = "Workfront Fusion connections config", description = "Workfront Fusion connections config")
    public @interface Cfg {

        String WORKFRONT_HOST_URL_NAME = "Workfront Host URL";
        String WORKFRONT_HOST_URL_DESC = "Workfront Host URL for API calls";
        String WORKFRONT_API_KEY_NAME = "Workfront API Key";
        String WORKFRONT_API_KEY_DESC = "Workfront API Key used to authenticate requests to the Workfront API";
        String WORKFRONT_API_VERSION_NUMBER_NAME = "Workfront API Key";
        String WORKFRONT_API_VERSION_NUMBER_DESC = "Workfront API Key used to authenticate requests to the Workfront API";
        String NEW_PROJECT_FORM_SUBMISSION_URL_NAME = "New Project Form Webhook URL";
        String NEW_PROJECT_FORM_SUBMISSION_URL_DESC = "Absolute URL to the New Project Form Webhook in Fusion";
        String LICENSEE_SUBMISSIONS_URL_NAME = "Workfront API URL for getting submissions";
        String LICENSEE_SUBMISSIONS_URL_DESC = "Workfront API URL for getting submissions for licensees";

        @AttributeDefinition(name = WORKFRONT_HOST_URL_NAME, description = WORKFRONT_HOST_URL_DESC, type = AttributeType.STRING)
        String workfront_host_url() default "";

        @AttributeDefinition(name = WORKFRONT_API_KEY_NAME, description = WORKFRONT_API_KEY_DESC, type = AttributeType.STRING)
        String workfront_api_key() default "";

        @AttributeDefinition(name = WORKFRONT_API_VERSION_NUMBER_NAME, description = WORKFRONT_API_VERSION_NUMBER_DESC, type = AttributeType.STRING)
        String workfront_api_version_number() default "";

        @AttributeDefinition(name = NEW_PROJECT_FORM_SUBMISSION_URL_NAME, description = NEW_PROJECT_FORM_SUBMISSION_URL_DESC, type = AttributeType.STRING)
        String new_project_form_submissions_url() default "";

        @AttributeDefinition(name = LICENSEE_SUBMISSIONS_URL_NAME, description = LICENSEE_SUBMISSIONS_URL_DESC, type = AttributeType.STRING)
        String licensee_submissions_url() default "";
    }

    private String workfront_host_url;
    private String workfront_api_key;
    private String workfront_api_version_number;
    private String new_project_form_submissions_url;
    private String licensee_submissions_url;

    @Activate
    protected void activate(final WorkfrontFusionConfig.Cfg cfg) {
        this.workfront_host_url = cfg.workfront_host_url();
        this.workfront_api_key = cfg.workfront_api_key();
        this.workfront_api_version_number = cfg.workfront_api_version_number();
        this.new_project_form_submissions_url = cfg.new_project_form_submissions_url();
        this.licensee_submissions_url = cfg.licensee_submissions_url();
    }

}