package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = RSGJobSchedulerConfig.class, immediate = true)
@Designate(ocd = RSGJobSchedulerConfig.Cfg.class)
public class RSGJobSchedulerConfig {

    @ObjectClassDefinition(name = "CAF RSG Job Schedule Config", description = "CAF RSG Scheduler config")
    public @interface Cfg {
        String PST_HOUR_NAME = "PST Hour";
        String PST_HOUR_DESCRIPTION = "Hour to start daily job. In PST 24 hour format (e.g., 23 for PST 11pm)";
        String MINUTE_NAME = "Minute";
        String MINUTE_DESCRIPTION = "Minute to start";

        @AttributeDefinition(name = PST_HOUR_NAME, description = PST_HOUR_DESCRIPTION, type = AttributeType.INTEGER)
        int pst_hour() default 1;

        @AttributeDefinition(name = MINUTE_NAME, description = MINUTE_DESCRIPTION, type = AttributeType.INTEGER)
        int minute() default 15;
    }

    private int pst_hour;
    private int minute;

    @Activate
    protected void activate(final RSGJobSchedulerConfig.Cfg cfg) {
        this.pst_hour = cfg.pst_hour();
        this.minute = cfg.minute();
    }

}