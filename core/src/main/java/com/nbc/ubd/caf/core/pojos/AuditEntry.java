package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AuditEntry {

	private String Category;
	private String Path;
	private String Time;
	private String Type;
	private String UserId;

	public String getCategory() {
		return Category;
	}

	public void setCategory(String category) {
		Category = category;
	}

	public String getPath() {
		return Path;
	}

	public void setPath(String path) {
		Path = path;
	}

	public String getTime() {
		return Time;
	}

	public void setTime(String time) {
		Time = time;
	}

	public String getType() {
		return Type;
	}

	public void setType(String type) {
		Type = type;
	}

	public String getUserId() {
		return UserId;
	}

	public void setUserId(String userId) {
		UserId = userId;
	}
}
