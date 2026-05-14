package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = PerfTestConfig.class, immediate = true)
@Designate(ocd = PerfTestConfig.Cfg.class)
public class PerfTestConfig {

    @ObjectClassDefinition(name = "Author or Publish runmodes designation config", description = "Author or Publish runmodes designation config")
    public @interface Cfg {

        String P = "P";
        String NUMBER_OF_USERS = "Number of test users to create / delete";
        String EMAIL_ADDRESS = "Email address to receive all email messages during performance tests";
        String PERF_TEST_MODE = "When true, no email will be sent after watermarking is complete";

        @AttributeDefinition(name = P, description = P, type = AttributeType.STRING)
        String p() default "";

        @AttributeDefinition(name = NUMBER_OF_USERS, description = NUMBER_OF_USERS, type = AttributeType.INTEGER)
        int number_of_users() default 100;

        @AttributeDefinition(name = EMAIL_ADDRESS, description = EMAIL_ADDRESS, type = AttributeType.STRING)
        String email_address() default "test@not-real-caf-nbcuni.com";

        @AttributeDefinition(name = PERF_TEST_MODE, description = PERF_TEST_MODE, type = AttributeType.BOOLEAN)
        boolean perf_test_mode() default false;
    }

    private String p;
    private int number_of_users;
    private String email_address;
    private boolean perf_test_mode;

    @Activate
    protected void activate(final PerfTestConfig.Cfg cfg) {
        this.p = cfg.p();
        this.number_of_users = cfg.number_of_users();
        this.email_address = cfg.email_address();
        this.perf_test_mode = cfg.perf_test_mode();
    }

}