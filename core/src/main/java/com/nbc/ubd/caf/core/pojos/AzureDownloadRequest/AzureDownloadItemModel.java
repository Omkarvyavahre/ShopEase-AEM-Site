package com.nbc.ubd.caf.core.pojos.AzureDownloadRequest;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AzureDownloadItemModel {

	private String assetUrl;
	private String path;
	private String fileName;
	private long fileSizeInBytes;
	private CAFConstants.DOWNLOAD_REQUEST_STATUS status = CAFConstants.DOWNLOAD_REQUEST_STATUS.REQUESTED;

	private String sasUrl;
	private boolean watermarkNeeded;

	private AzureDownloadAssetSettingsModel assetSettingsModel;
}
