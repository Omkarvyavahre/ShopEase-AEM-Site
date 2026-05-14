package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = DirectURLAccessConfig.class, immediate = true)
@Designate(ocd = DirectURLAccessConfig.Cfg.class)
public class DirectURLAccessConfig {

    @ObjectClassDefinition(name = "Direct URL Access config", description = "Applicable to publish only")
    public @interface Cfg {

        String ENABLE_PDF_WATERMARK_CHECK_NAME = "PDF Watermark Check";
        String ENABLE_PDF_WATERMARK_CHECK_DESCRIPTION = "When enabled, direct requests for pdfs (used in the pdf viewer on the details page) are only allowed when watermarking is not enabled for that user and that asset.";
        String ENABLE_VIDEO_WATERMARK_CHECK_NAME = "Video Watermark Check";
        String ENABLE_VIDEO_WATERMARK_CHECK_DESCRIPTION = "When enabled, direct requests for videos (used in the video viewer on the details page) are only allowed when watermarking is not enabled for that user and that asset.";

        @AttributeDefinition(name = ENABLE_PDF_WATERMARK_CHECK_NAME, description = ENABLE_PDF_WATERMARK_CHECK_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean pdf_watermark_check_enabled() default true;

        @AttributeDefinition(name = ENABLE_VIDEO_WATERMARK_CHECK_NAME, description = ENABLE_VIDEO_WATERMARK_CHECK_DESCRIPTION, type = AttributeType.BOOLEAN)
        boolean video_watermark_check_enabled() default true;
    }

    private boolean pdf_watermark_check_enabled;
    private boolean video_watermark_check_enabled;

    @Activate
    protected void activate(final DirectURLAccessConfig.Cfg cfg) {
        this.pdf_watermark_check_enabled = cfg.pdf_watermark_check_enabled();
        this.video_watermark_check_enabled = cfg.video_watermark_check_enabled();
    }

}