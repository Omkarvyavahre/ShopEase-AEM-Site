package com.nbc.ubd.caf.core.pojos.AzureUserCollections;

import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureUserCollectionsModel {

	private AzureUserModel user;
	private String host;
	private Collection<AzureUserCollectionModel> collections;
	private String errorMessage;

}
