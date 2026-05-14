package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AuthorUserReplicatedEventHandlerConfig.class, immediate = true)
@Designate(ocd = AuthorUserReplicatedEventHandlerConfig.Cfg.class)
public class AuthorUserReplicatedEventHandlerConfig {

    @ObjectClassDefinition(name = "CAF Author User Replicated Event Handler Settings", description = "CAF Author User Replicated Event Handler Settings")
    public @interface Cfg {

        String DISABLE_EXECUTION = "True to disable execution for new instances. Default is false.";

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;
    }

    private boolean disable_execution;

    @Activate
    protected void activate(final AuthorUserReplicatedEventHandlerConfig.Cfg cfg) {
        this.disable_execution = cfg.disable_execution();
    }

}