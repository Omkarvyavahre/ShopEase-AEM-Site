package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AnnouncementsListenerConfig.class, immediate = true)
@Designate(ocd = AnnouncementsListenerConfig.Cfg.class)
public class AnnouncementsListenerConfig {

    @ObjectClassDefinition(name = "CAF Announcements Settings", description = "CAF Announcements Settings")
    public @interface Cfg {

        String ENABLE_SENDING_ANNOUNCEMENTS_NAME = "Enable Sending";
        String ENABLE_SENDING_ANNOUNCEMENTS_DESCRIPTION = "True / False toggle for enabling announcements emails to be sent. Default is false.";

        @AttributeDefinition(name = ENABLE_SENDING_ANNOUNCEMENTS_NAME, description = ENABLE_SENDING_ANNOUNCEMENTS_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean sending_enabled() default false;
    }

    private boolean sending_enabled;

    @Activate
    protected void activate(final AnnouncementsListenerConfig.Cfg cfg) {
        this.sending_enabled = cfg.sending_enabled();
    }
}