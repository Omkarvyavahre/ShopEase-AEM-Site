package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = CAFFeatureFlagConfig.class, immediate = true)
@Designate(ocd = CAFFeatureFlagConfig.Cfg.class)
public class CAFFeatureFlagConfig {

    @ObjectClassDefinition(name = "CAF Feature Flag Settings", description = "CAF Feature Flag Settings")
    public @interface Cfg {

        String FEATURE_FLAG = "String designating the feature version used in code.";
        String FEATURE_FLAG_ADMIN_DEBUG = "String designating the feature version used in code, specific to admin testing / debugging.";

        @AttributeDefinition(name = FEATURE_FLAG, description = FEATURE_FLAG, type = AttributeType.STRING)
        String feature_flag() default "";

        @AttributeDefinition(name = FEATURE_FLAG_ADMIN_DEBUG, description = FEATURE_FLAG_ADMIN_DEBUG, type = AttributeType.STRING)
        String feature_flag_admin_debug() default "";
    }

    private String feature_flag;
    private String feature_flag_admin_debug;

    @Activate
    protected void activate(final CAFFeatureFlagConfig.Cfg cfg) {
        this.feature_flag = cfg.feature_flag();
        this.feature_flag_admin_debug = cfg.feature_flag_admin_debug();
    }

}