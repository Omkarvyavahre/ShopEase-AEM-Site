package com.nbc.ubd.caf.core.pojos.AzureDownloadRequest;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AzureDownloadRequestZipFileModel {

	private long zipFileFileSize;
	private int numberOfFiles;
	private double totalZipTime;
	private String blobPath;
	private String sasUrl;
}
