package com.nbc.ubd.caf.core.config;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Component(service = AuthorUserAddedListenerConfig.class, immediate = true)
@Designate(ocd = AuthorUserAddedListenerConfig.Cfg.class)
public class AuthorUserAddedListenerConfig {

    @ObjectClassDefinition(name = "CAF Author User Added Listener Settings", description = "CAF Author User Added Listener Settings")
    public @interface Cfg {

        String DISABLE_EXECUTION = "True to disable execution for new instances. Default is false.";

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;
    }

    private boolean disable_execution;

    @Activate
    protected void activate(final AuthorUserAddedListenerConfig.Cfg cfg) {
        this.disable_execution = cfg.disable_execution();
    }

    public boolean isDisable_execution() { return this.disable_execution; }
}