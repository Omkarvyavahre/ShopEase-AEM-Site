package com.nbc.ubd.caf.core.pojos;

import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadItemModel;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class AllowedDownloads {

	private List<AzureDownloadItemModel> AllowedDownloadItems = null;
	private int TotalAssets = 0;
	private int NumAssetsWithAllowedAccess = 0;

}
