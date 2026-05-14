package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collections;
import java.util.List;

@Getter
@Setter
public class UtilsFolderCugs {

	private List<UtilsFolderCug> cugs;

	public List<UtilsFolderCug> getCugs() {
		return Collections.unmodifiableList(cugs);
	}

	public void setCugs(List<UtilsFolderCug> cugs) {
		this.cugs = Collections.unmodifiableList(cugs);
	}

}