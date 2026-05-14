package com.nbc.ubd.caf.core.pojos.AzureUserDownloadsList;

import com.nbc.ubd.caf.core.pojos.AzureDownloadRequest.AzureDownloadRequestModel;
import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureUserDownloadsListModel {

	private Collection<AzureDownloadRequestModel> downloads;

}
