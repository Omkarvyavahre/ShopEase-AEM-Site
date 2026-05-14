package com.nbc.ubd.caf.core.config;


import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = EmailSettingsConfig.class, immediate = true)
@Designate(ocd = EmailSettingsConfig.Cfg.class)
public class EmailSettingsConfig {

    @ObjectClassDefinition(name = "CAF Extended Email Configuration", description = "CAF Extended Email Configuration")
    public @interface Cfg {

        String ADMIN_EMAIL_ADDRESSES_NAME = "Admin Email Addresses - CAF";
        String ADMIN_EMAIL_ADDRESSES_DESCRIPTION = "Comma-delimited list of email addresses that get copies of new user registration emails from the current environment instance";
        String SEND_REGISTRATION_EMAILS_NAME = "Send Registration Emails";
        String SEND_REGISTRATION_EMAILS_DESCRIPTION = "If true, the two registration emails will be sent to the end user during the registration process, and one sent to GAM. Default is true.";
        String ADMIN_EMAIL_ADDRESSES_NAME_ULH = "Admin Email Addresses - CAF";
        String SEND_REGISTRATION_EMAILS_NAME_ULH = "Send Registration Emails - ULH";

        @AttributeDefinition(name = ADMIN_EMAIL_ADDRESSES_NAME, description = ADMIN_EMAIL_ADDRESSES_DESCRIPTION, type = AttributeType.STRING)
        String admin_email_addresses_as_csv() default "";

        @AttributeDefinition(name = SEND_REGISTRATION_EMAILS_NAME, description = SEND_REGISTRATION_EMAILS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean send_registration_emails() default true;

        @AttributeDefinition(name = ADMIN_EMAIL_ADDRESSES_NAME_ULH, description = ADMIN_EMAIL_ADDRESSES_DESCRIPTION, type = AttributeType.STRING)
        String admin_email_addresses_as_csv_ulh() default "";

        @AttributeDefinition(name = SEND_REGISTRATION_EMAILS_NAME_ULH, description = SEND_REGISTRATION_EMAILS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean send_registration_emails_ulh() default true;
    }

    private String admin_email_addresses_as_csv;
    private boolean send_registration_emails;
    private String admin_email_addresses_as_csv_ulh;
    private boolean send_registration_emails_ulh;

    @Activate
    protected void activate(final EmailSettingsConfig.Cfg cfg) {
        this.admin_email_addresses_as_csv = cfg.admin_email_addresses_as_csv();
        this.send_registration_emails = cfg.send_registration_emails();
        this.admin_email_addresses_as_csv_ulh = cfg.admin_email_addresses_as_csv_ulh();
        this.send_registration_emails_ulh = cfg.send_registration_emails_ulh();
    }

}