package com.nbc.ubd.caf.core.pojos.AzureTagsUpload;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureTagsUploadModel {

	private String runMode;
	private Collection<AzureTagModel> tags;

}
