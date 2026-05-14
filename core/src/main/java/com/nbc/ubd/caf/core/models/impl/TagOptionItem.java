package com.nbc.ubd.caf.core.models.impl;

import com.adobe.cq.wcm.core.components.models.form.OptionItem;
import com.day.cq.tagging.Tag;
import lombok.Setter;

import java.util.Locale;

public class TagOptionItem implements OptionItem {
  private Tag tag;
  private Locale locale;
  @Setter
  private boolean selected;

  public TagOptionItem(Tag tag, Locale locale, boolean selected) {
    this.tag = tag;
    this.locale = locale;
    this.selected = selected;
  }

  @Override
  public boolean isSelected() {
    return selected;
  }

  @Override
  public boolean isDisabled() {
    return false;
  }

  @Override
  public String getValue() {
    if (tag != null) {
      return tag.getTagID();
    }
    return "";
  }

  @Override
  public String getText() {
    if (tag != null) {
      return tag.getTitle(locale);
    }
    return "";
  }
}
