package com.nbc.ubd.caf.core.config;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Component(service = RunModesConfig.class, immediate = true)
@Designate(ocd = RunModesConfig.Cfg.class)
public class RunModesConfig {

    @ObjectClassDefinition(name = "Author or Publish runmodes designation config", description = "Author or Publish runmodes designation config")
    public @interface Cfg {

        String RUN_MODE_DESIGNATION = "Array of runmode designations";

        @AttributeDefinition(name = RUN_MODE_DESIGNATION, description = RUN_MODE_DESIGNATION, type = AttributeType.STRING)
        String[] run_modes() default {""};
    }

    private String[] run_modes;

    @Activate
    protected void activate(final RunModesConfig.Cfg cfg) {
        this.run_modes = cfg.run_modes();
    }

    public List<String> getRunModes() {
        return Collections.unmodifiableList(Arrays.asList(this.run_modes));
    }
}