package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collections;
import java.util.List;

@Getter
@Setter
public class UtilsUserPaths {

	private List<UtilsUserPath> allowedPaths;

	private List<UtilsUserPath> excludedPaths;

	public List<UtilsUserPath> getAllowedPaths() {
		return Collections.unmodifiableList(allowedPaths);
	}

	public void setAllowedPaths(List<UtilsUserPath> allowedPaths) {
		this.allowedPaths = Collections.unmodifiableList(allowedPaths);
	}

	public List<UtilsUserPath> getExcludedPaths() {
		return Collections.unmodifiableList(excludedPaths);
	}

	public void setExcludedPaths(List<UtilsUserPath> excludedPaths) {
		this.excludedPaths = Collections.unmodifiableList(excludedPaths);
	}

}