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

@Component(service = AssetRenditionsListenerConfig.class, immediate = true)
@Designate(ocd = AssetRenditionsListenerConfig.Cfg.class)
public class AssetRenditionsListenerConfig {

    @ObjectClassDefinition(name = "CAF Custom Renditions Settings", description = "CAF Custom Renditions Settings")
    public @interface Cfg {

        String DO_RENDITIONS = "Enable / Disable external rendition generation";
        String RENDITIONS = "Rendition settings in this format: 'width:height:pipeDelimitedExtensionsList:renditionMimeType:pipeDelimitedRenditionExtensions' without the quotes. E.g., 1280:1280:tif|tiff:image/jpeg:jpeg";
        String AZURE_URL = "Azure Function URL";
        String AZURE_KEY = "Azure Function Key / Code";


        @AttributeDefinition(name = DO_RENDITIONS, description = DO_RENDITIONS, type = AttributeType.BOOLEAN)
        boolean do_renditions() default true;

        @AttributeDefinition(name = RENDITIONS, description = RENDITIONS, type = AttributeType.STRING)
        String[] renditions_settings() default {""};

        @AttributeDefinition(name = AZURE_URL, description = AZURE_URL, type = AttributeType.STRING)
        String azure_url() default "";

        @AttributeDefinition(name = AZURE_KEY, description = AZURE_KEY, type = AttributeType.STRING)
        String azure_key() default "";
    }

    private boolean do_renditions;

    private String[] renditions_settings;

    private String azure_url;

    private String azure_key;

    @Activate
    protected void activate(final AssetRenditionsListenerConfig.Cfg cfg) {
        this.do_renditions = cfg.do_renditions();
        this.renditions_settings = cfg.renditions_settings();
        this.azure_url = cfg.azure_url();
        this.azure_key = cfg.azure_key();
    }

    public boolean isDo_renditions() {
        return this.do_renditions;
    }

    public List<String> getRenditions_settings() {
        return Collections.unmodifiableList(Arrays.asList(this.renditions_settings));
    }

    public String getAzure_url() {
        return this.azure_url;
    }

    public String getAzure_key() {
        return this.azure_key;
    }

}