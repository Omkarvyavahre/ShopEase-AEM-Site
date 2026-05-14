package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = PublishUserAddedChangedListenerConfig.class, immediate = true)
@Designate(ocd = PublishUserAddedChangedListenerConfig.Cfg.class)
public class PublishUserAddedChangedListenerConfig {

    @ObjectClassDefinition(name = "CAF Publish User Added Changed Listener Settings", description = "CAF Publish User Added Changed Listener Settings")
    public @interface Cfg {

        String DISABLE_EXECUTION = "True to disable execution for new instances. Default is false.";
        String DISABLE_USER_SYNC_EXECUTION = "True to disable user sync execution from publish. Default is false.";
        String DISABLE_SAVE_GROUPS = "True to disable execution for saving groups to profile node. Default is false.";

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;

        @AttributeDefinition(name = DISABLE_USER_SYNC_EXECUTION, description = DISABLE_USER_SYNC_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_user_sync() default false;

        @AttributeDefinition(name = DISABLE_SAVE_GROUPS, description = DISABLE_SAVE_GROUPS, type = AttributeType.BOOLEAN)
        boolean disable_save_groups() default false;
    }

    private boolean disable_execution;
    private boolean disable_user_sync;
    private boolean disable_save_groups;

    @Activate
    protected void activate(final PublishUserAddedChangedListenerConfig.Cfg cfg) {
        this.disable_execution = cfg.disable_execution();
        this.disable_user_sync = cfg.disable_user_sync();
        this.disable_save_groups = cfg.disable_save_groups();
    }

}