package com.nbc.ubd.caf.core.pojos;

import com.day.cq.dam.api.Asset;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DownloadAssetAndMetadata {

	private Asset Asset = null;
	private String DetailsPageUrl = null;
	private String AssetPath = null;

}