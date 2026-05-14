package com.nbc.ubd.caf.core.models.impl;

import com.adobe.aem.commons.assetshare.components.predicates.AbstractPredicate;
import com.adobe.aem.commons.assetshare.configuration.Config;
import com.adobe.aem.commons.assetshare.search.impl.predicateevaluators.PropertyValuesPredicateEvaluator;
import com.adobe.aem.commons.assetshare.util.PredicateUtil;
import com.adobe.cq.export.json.ComponentExporter;
import com.adobe.cq.export.json.ExporterConstants;
import com.adobe.cq.wcm.core.components.models.form.OptionItem;
import com.adobe.cq.wcm.core.components.models.form.Options;
import com.adobe.cq.wcm.core.components.models.form.Options.Type;
import com.day.cq.search.eval.JcrPropertyPredicateEvaluator;
import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.models.CustomTagsPredicate;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.annotations.*;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nonnull;
import javax.annotation.PostConstruct;
import javax.inject.Named;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Model(
        adaptables = {SlingHttpServletRequest.class},
        adapters = {CustomTagsPredicate.class, ComponentExporter.class}, // Adapts to the CC model interface, that is inherited by the ASC component that this CAF component inherits
        resourceType = CustomTagsPredicateImpl.RESOURCE_TYPE, // Maps to CAF component, not the CC or ASC component
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL // No properties? No problem!
)
@Exporter(name = ExporterConstants.SLING_MODEL_EXPORTER_NAME, extensions = ExporterConstants.SLING_MODEL_EXTENSION)
public class CustomTagsPredicateImpl extends AbstractPredicate implements CustomTagsPredicate {

  private transient final Logger logger = LoggerFactory.getLogger(this.getClass());
  protected static final String RESOURCE_TYPE = "caf/components/asset-share-commons/search/tags";

  private static final String SORT_ALPHABETICAL = "alphabetical";
  private static final String SORT_NATURAL = "natural";

  @Self
  @Required
  SlingHttpServletRequest request;

  @Self
  @Required
  private Options coreOptions;

  @ValueMapValue(name = "type")
  private String typeString;

  @ValueMapValue
  private String property;

  @ValueMapValue
  @Named("and")
  @Default(booleanValues = false)
  private boolean and;

  @ValueMapValue
  @Default(values = SORT_NATURAL)
  private String displayOrder;

  @ValueMapValue
  @Default(values = JcrPropertyPredicateEvaluator.OP_EQUALS)
  private String operation;

  @ValueMapValue
  private boolean expanded;

  @Override
  public boolean isExpanded() {

    if (!expanded) {
      String qs = request.getQueryString();
      if (!StringUtils.isEmpty(qs)) {
        if (qs.contains("&tid=") && qs.contains(this.property)) {
          return true;
        }
      }

      // Handling incoming request query params
      return StringUtils.isNotBlank(getInitialValue()) || !getInitialValues().isEmpty();
    }

    return true;
  }


  private String valueFromRequest;
  private ValueMap valuesFromRequest;

  @PostConstruct
  protected void init() {
    initPredicate(request, coreOptions);
  }

  public Type getType() {
    return coreOptions.getType();
  }

  /* Property Predicate Specific */

  public String getSubType() {
    //support variation of Checkboxes
    return typeString;
  }

  @Override
  public String getProperty() {
    return StringUtils.defaultIfBlank(property, "jcr:content/metadata/cq:tags");
  }

  @Override
  public String getName() {
    return PropertyValuesPredicateEvaluator.PREDICATE_NAME;
  }

  @Override
  public String getValuesKey() {
    return PropertyValuesPredicateEvaluator.VALUES;
  }

  public boolean hasOperation() {
    return StringUtils.isNotBlank(operation);
  }

  public String getOperation() {
    return operation;
  }

  public boolean hasAnd() {
    return and;
  }

  public Boolean getAnd() {
    return and;
  }

  public List<OptionItem> getItems() {
    final List<OptionItem> items = new ArrayList<OptionItem>();
    final TagManager tagManager = request.getResourceResolver().adaptTo(TagManager.class);
    // This finds the tags applies to the component resource
    final Tag[] tags = tagManager.getTags(request.getResource());

    if (tags != null) {
      final ValueMap initialValues = getInitialValues();
      final Locale locale = request.adaptTo(Config.class).getLocale();

      // custom CAF addition to enable sending query with a tag id in the querystring as tid
      String tid = null;
      RequestParameter tidParam = request.getRequestParameter(CAFConstants.QSTRING_TID);
      if (null != tidParam) {
        tid = tidParam.getString();
      }

      for (final Tag tag : tags) {
        TagOptionItem item = new TagOptionItem(tag, locale, PredicateUtil.isOptionInInitialValues(tag.getTagID(), initialValues));
        if (StringUtils.isNotEmpty(tid) && tid.equals(tag.getTagID()) && !item.isSelected()) {
          item.setSelected(true);
        }
        items.add(item);
      }
    }

    if (SORT_ALPHABETICAL.equals(displayOrder)) {
      Collections.sort(items, new AlphabeticalOptionItems());
    }

    return items;
  }

  @Override
  public boolean isReady() {
    final TagManager tagManager = request.getResourceResolver().adaptTo(TagManager.class);
    return tagManager.getTags(request.getResource()).length > 0;
  }

  @Override
  public String getInitialValue() {
    if (valueFromRequest == null) {
      valueFromRequest = PredicateUtil.getInitialValue(request, this, PropertyValuesPredicateEvaluator.VALUES);
    }

    return valueFromRequest;
  }

  @Override
  public ValueMap getInitialValues() {
    if (valuesFromRequest == null) {
      valuesFromRequest = PredicateUtil.getInitialValues(request, this, PropertyValuesPredicateEvaluator.VALUES);
    }

    return valuesFromRequest;
  }

  @Nonnull
  @Override
  public String getExportedType() {
    return RESOURCE_TYPE;
  }
}

