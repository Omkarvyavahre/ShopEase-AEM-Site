package com.nbc.ubd.caf.core.models;

import com.adobe.aem.commons.assetshare.components.predicates.Predicate;
import com.day.cq.search.PredicateGroup;
import org.osgi.annotation.versioning.ConsumerType;

import java.util.List;
import java.util.Map;

@ConsumerType
public interface CustomPagePredicate extends Predicate {
  String getOrderBy();
  
  String getOrderBySort();
  
  int getLimit();
  
  String getGuessTotal();
  
  List<String> getPaths();
  
  PredicateGroup getPredicateGroup();
  
  PredicateGroup getPredicateGroup(ParamTypes... paramVarArgs);
  
  @Deprecated
  Map<String, String> getParams();
  
  @Deprecated
  Map<String, String> getParams(ParamTypes... paramVarArgs);
  
  public enum ParamTypes {
    NODE_TYPE, PATH, GUESS_TOTAL, OFFSET, LIMIT, HIDDEN_PREDICATES, SEARCH_PREDICATES, ORDERBY, FACETSTRATEGY, EMBARGOEND, EMBARGOENDPOD;
  }
}