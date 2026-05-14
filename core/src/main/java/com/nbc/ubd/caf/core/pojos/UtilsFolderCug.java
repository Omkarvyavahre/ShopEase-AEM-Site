package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UtilsFolderCug {

	private String path;

	private String type;

	private String cug;

	public String getPath() {
		return path;
	}

	public void setPath(String path) {
		this.path = path;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getCug() {
		return cug;
	}

	public void setCug(String cug) {
		this.cug = cug;
	}

}