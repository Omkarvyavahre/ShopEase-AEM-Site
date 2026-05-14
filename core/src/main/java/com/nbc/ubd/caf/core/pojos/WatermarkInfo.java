package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Date;

@Getter
@Setter
public class WatermarkInfo {

	private String assetPath;
	private boolean watermarkRequired;
	private String pagelevel;
	private String pagelevelPageNumbers;
	private String imagelevel;
	private String imagelevelFileTypes;
	private String imagelevelPageNumbers;
	private String formattingText;
	private String formattingStyle;
	private String formattingWeight;
	private String formattingFontStyle;
	private String restrictions;
	private String renditionPathToWatermark;
	private Date renditionCreatedDate = new Date();
	private Date metadataModifiedDate = new Date();

}
