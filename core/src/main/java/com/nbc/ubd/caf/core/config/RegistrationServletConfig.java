package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = RegistrationServletConfig.class, immediate = true)
@Designate(ocd = RegistrationServletConfig.Cfg.class)
public class RegistrationServletConfig {

    @ObjectClassDefinition(name = "CAF Registration Form Submission Settings", description = "CAF Registration Form Submission Settings")
    public @interface Cfg {

        String EMAIL_ALL_ADMINS_ON_NEW_REGISTRATION_NAME = "Email All Admins";
        String EMAIL_ALL_ADMINS_ON_NEW_REGISTRATION_DESCRIPTION = "If true, send email to all members of the workflow participant step group on new user registration";

        @AttributeDefinition(name = EMAIL_ALL_ADMINS_ON_NEW_REGISTRATION_NAME, description = EMAIL_ALL_ADMINS_ON_NEW_REGISTRATION_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean send_admin_emails_on_all_new_user_registration() default true;
    }

    private boolean send_admin_emails_on_all_new_user_registration;

    @Activate
    protected void activate(final RegistrationServletConfig.Cfg cfg) {
        this.send_admin_emails_on_all_new_user_registration = cfg.send_admin_emails_on_all_new_user_registration();
    }

}