package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = PullFolderMetadataConfig.class, immediate = true)
@Designate(ocd = PullFolderMetadataConfig.Cfg.class)
public class PullFolderMetadataConfig {

    @ObjectClassDefinition(name = "CAF Listener to determine if assets should be overwritten with folder metadata on add/change", description = "CAF Folder Metadata Inheritance Config Settings")
    public @interface Cfg {

        String APPEND_TAGS_MODE = "When True, append folder tags to any existing asset tags. When false, replace asset tags with folder tags, if folder tags exist. Default is true.";
        String OVERWRITE_ASSET_STATE = "True to overwrite CAF Asset State (standard, suspend, archive) from the folder level. Default is false.";
        String DISABLE_EXECUTION = "True to disable the folder propagation workflow for new instances. Default is false.";

        @AttributeDefinition(name = APPEND_TAGS_MODE, description = APPEND_TAGS_MODE, type = AttributeType.BOOLEAN)
        boolean append_tags_mode() default true;

        @AttributeDefinition(name = OVERWRITE_ASSET_STATE, description = OVERWRITE_ASSET_STATE, type = AttributeType.BOOLEAN)
        boolean overwrite_existing_asset_state() default false;

        @AttributeDefinition(name = DISABLE_EXECUTION, description = DISABLE_EXECUTION, type = AttributeType.BOOLEAN)
        boolean disable_execution() default false;
    }

    private boolean append_tags_mode;
    private boolean overwrite_existing_asset_state;
    private boolean disable_execution;

    @Activate
    protected void activate(final PullFolderMetadataConfig.Cfg cfg) {
        this.append_tags_mode = cfg.append_tags_mode();
        this.overwrite_existing_asset_state = cfg.overwrite_existing_asset_state();
        this.disable_execution = cfg.disable_execution();
    }

}