package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.SortedSet;

@Getter
@Setter
public class AllowedTagCheck {

	private boolean TagAllowed = Boolean.FALSE;
	private SortedSet<String> TagSortedSet = null;

}
