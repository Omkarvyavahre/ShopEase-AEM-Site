package com.nbc.ubd.caf.core.pojos.AzureDownloadRequest;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureDownloadRequestModel {

	private String id;
	private AzureUserModel user;
	private String host;

	private Collection<AzureDownloadItemModel> assetDownloadItems;

	private String aemRequestId;

	private CAFConstants.DOWNLOAD_REQUEST_STATUS status = CAFConstants.DOWNLOAD_REQUEST_STATUS.REQUESTED;

	private boolean skipWatermarking;

	private String createdDate;
	private String startTime;
	private String endTime;

	private boolean isTest = false;
	private String testGroupId;

	private String sortFileName;
	private long sortFileSize;

	private AzureDownloadRequestZipFileModel zipFileInfo;
}
