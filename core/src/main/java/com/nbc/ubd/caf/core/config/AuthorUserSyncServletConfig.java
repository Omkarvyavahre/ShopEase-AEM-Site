package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AuthorUserSyncServletConfig.class, immediate = true)
@Designate(ocd = AuthorUserSyncServletConfig.Cfg.class)
public class AuthorUserSyncServletConfig {

    @ObjectClassDefinition(name = "CAF Author User Sync From Publish Listener Settings", description = "CAF Author User Sync From Publish Listener Settings")
    public @interface Cfg {

        String DISABLE_EXECUTION = "True to disable execution for new instances. Default is false.";

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;
    }

    private boolean disable_execution;

    @Activate
    protected void activate(final AuthorUserSyncServletConfig.Cfg cfg) {
        this.disable_execution = cfg.disable_execution();
    }

}