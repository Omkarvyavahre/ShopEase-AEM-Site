package com.nbc.ubd.caf.core.pojos.AzureDownloadRequest;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AzureDownloadAssetSettingsModel {

	private String path;
	private String assetUrl;
	private Boolean doWatermark;
	private String pagelevel;
	private String pagelevelPageNumbers;
	private String imagelevel;
	private String imagelevelFileTypes;
	private String imagelevelPageNumbers;
	private String wmFormattingText;
	private String wmFormattingStyle;
	private String wmFormattingWeight;
	private String wmFormattingFontStyle;
	private String wmInfoFromAEM;
}
