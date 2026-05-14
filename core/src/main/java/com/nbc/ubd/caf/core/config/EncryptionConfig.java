package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = EncryptionConfig.class, immediate = true)
@Designate(ocd = EncryptionConfig.Cfg.class)
public class EncryptionConfig {

    @ObjectClassDefinition(name = "CAF Encryption Config", description = "CAF Encryption config settings")
    public @interface Cfg {

        String ENCRYPTION_SALT_NAME = "Salt String";
        String ENCRYPTION_SALT_DESCRIPTION = "Used as an encryption salt for the Adobe Launch data layer and any other CAFUtils.EcryptionUtil leverage.";

        @AttributeDefinition(name = ENCRYPTION_SALT_NAME, description = ENCRYPTION_SALT_DESCRIPTION, type = AttributeType.STRING)
        String encryption_salt() default "";
    }

    private String encryption_salt;

    @Activate
    protected void activate(final EncryptionConfig.Cfg cfg) {
        this.encryption_salt = cfg.encryption_salt();
    }

}