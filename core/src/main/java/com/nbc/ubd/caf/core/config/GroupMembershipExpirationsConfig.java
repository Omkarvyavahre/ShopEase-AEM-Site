package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = GroupMembershipExpirationsConfig.class, immediate = true)
@Designate(ocd = GroupMembershipExpirationsConfig.Cfg.class)
public class GroupMembershipExpirationsConfig {

    @ObjectClassDefinition(name = "Group Membership Expirations config", description = "CAF Group Membership expirations config settings")
    public @interface Cfg {

        String EXPIRATION_DAYS_NAME = "Expiration Days";
        String EXPIRATION_DAYS_DESCRIPTION = "Default number of days since a user was added to a M_ group that a user will get automatically removed from the group.";
        String EXPIRATION_WARNING_DAYS_THRESHOLD_NAME = "Warning Days Threshold";
        String EXPIRATION_WARNING_DAYS_THRESHOLD_DESCRIPTION = "Number of days within which an upcoming expiration will be included in daily admin emails.";
        String DO_REMOVALS_NAME = "Do Removals";
        String DO_REMOVALS_DESCRIPTION = "Do Removals if users are found to have expired group memberships.";
        String EMAIL_ADDRESS_NAME = "Email Address";
        String EMAIL_ADDRESS_DESCRIPTION = "Email address to send daily reports to.";
        String PST_HOUR_NAME = "PST Hour";
        String PST_HOUR_DESCRIPTION = "Hour to start daily job. In PST 24 hour format (e.g., 23 for PST 11pm)";
        String MINUTE_NAME = "Minute";
        String MINUTE_DESCRIPTION = "Minute to start";

        @AttributeDefinition(name = EXPIRATION_DAYS_NAME, description = EXPIRATION_DAYS_DESCRIPTION, type = AttributeType.INTEGER)
        int expiration_days() default 365;

        @AttributeDefinition(name = EXPIRATION_WARNING_DAYS_THRESHOLD_NAME, description = EXPIRATION_WARNING_DAYS_THRESHOLD_DESCRIPTION, type = AttributeType.INTEGER)
        int warning_days() default 30;

        @AttributeDefinition(name = DO_REMOVALS_NAME, description = DO_REMOVALS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean do_removals() default false;

        @AttributeDefinition(name = EMAIL_ADDRESS_NAME, description = EMAIL_ADDRESS_DESCRIPTION, type = AttributeType.STRING)
        String email_address() default "";

        @AttributeDefinition(name = PST_HOUR_NAME, description = PST_HOUR_DESCRIPTION, type = AttributeType.INTEGER)
        int pst_hour() default 1;

        @AttributeDefinition(name = MINUTE_NAME, description = MINUTE_DESCRIPTION, type = AttributeType.INTEGER)
        int minute() default 15;
    }

    private int expiration_days;
    private int warning_days;
    private boolean do_removals;
    private String email_address;
    private int pst_hour;
    private int minute;

    @Activate
    protected void activate(final GroupMembershipExpirationsConfig.Cfg cfg) {
        this.expiration_days = cfg.expiration_days();
        this.warning_days = cfg.warning_days();
        this.do_removals = cfg.do_removals();
        this.email_address = cfg.email_address();
        this.pst_hour = cfg.pst_hour();
        this.minute = cfg.minute();
    }

}