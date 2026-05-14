package com.nbc.ubd.caf.core.models;

import com.adobe.aem.commons.assetshare.content.AssetModel;
import org.osgi.annotation.versioning.ConsumerType;

import java.util.Collection;

@ConsumerType
public interface ASCCustomCollection {
  Collection<AssetModel> getAssets();
  
  Collection<String> getPaths();
}
