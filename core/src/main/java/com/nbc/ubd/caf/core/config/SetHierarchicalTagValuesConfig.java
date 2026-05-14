package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = SetHierarchicalTagValuesConfig.class, immediate = true)
@Designate(ocd = SetHierarchicalTagValuesConfig.Cfg.class)
public class SetHierarchicalTagValuesConfig {

    @ObjectClassDefinition(name = "CAF Set Hierarchical Values Workflow Settings", description = "CAF Set Hierarchical Values Workflow Settings")
    public @interface Cfg {

        String DISABLE_EXECUTION = "True to disable execution for new instances. Default is false.";

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;
    }

    private boolean disable_execution;

    @Activate
    protected void activate(final SetHierarchicalTagValuesConfig.Cfg cfg) {
        this.disable_execution = cfg.disable_execution();
    }

}