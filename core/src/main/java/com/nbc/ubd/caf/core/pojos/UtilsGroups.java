package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collections;
import java.util.List;

@Getter
@Setter
public class UtilsGroups {

	private List<UtilsGroup> groupsUserIsIn;

	public List<UtilsGroup> getGroupsUserIsIn() {
		return Collections.unmodifiableList(groupsUserIsIn);
	}

	public void setGroupsUserIsIn(List<UtilsGroup> groupsUserIsIn) {
		this.groupsUserIsIn = Collections.unmodifiableList(groupsUserIsIn);
	}

}