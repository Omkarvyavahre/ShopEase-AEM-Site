package com.nbc.ubd.caf.core.pojos.AzureUserCollections;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureUserCollectionModel {

	private String id;
	private Collection<String> assetPaths;
	private String collectionName;
	private String thumbnail;
	private long totalBytes;
	private String formattedSize;

}
