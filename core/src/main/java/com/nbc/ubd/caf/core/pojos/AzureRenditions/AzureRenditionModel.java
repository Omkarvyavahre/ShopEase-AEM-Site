package com.nbc.ubd.caf.core.pojos.AzureRenditions;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AzureRenditionModel {

	private String Host;
	private String AssetUrl;
	private String AssetPath;
	private String FileName;
	private String SasUrl;
	private String ContainerName;
	private long Width = 0;
	private long Height = 0;
	private String MimeType;
	private String RenditionExtension;
	private String RenditionFileName;
	private CAFConstants.RENDITION_TYPES RenditionType;

}