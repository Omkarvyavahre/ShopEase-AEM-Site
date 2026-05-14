package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UtilsGroup {

	private String groupId;
	private String groupName;

	public String getGroupId() {
		return this.groupId;
	}

	public void setGroupId(String groupId) {
		this.groupId = groupId;
	}

	public String getGroupName() {
		return this.groupName;
	}

	public void setGroupName(String groupName) {
		this.groupName = groupName;
	}
}