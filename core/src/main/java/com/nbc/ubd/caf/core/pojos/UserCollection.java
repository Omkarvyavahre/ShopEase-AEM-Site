package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class UserCollection {

	private int count;

	private String collectionName;

	private String thumbnail;
	
	private Map<String,String> imageCollectionListMap;

}