package com.nbc.ubd.caf.core.utilities;

import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class SchemaTagFieldResolverUtils {

	private static final String TAGS_BASE = "/content/cq:tags";

	public static ConcurrentHashMap<String, String> GetSchemaTagsMap(String assetOrFolderPath, ResourceResolver serviceResourceResolver) {
		ConcurrentHashMap<String, String> schemaTagsMap = new ConcurrentHashMap<>();

		String schemaPath = findSchemaPathForAsset(assetOrFolderPath, serviceResourceResolver);
		if (StringUtils.isNotEmpty(schemaPath)) {
			Resource schemaRoot = serviceResourceResolver.getResource(schemaPath);
			schemaTagsMap = getTagMappingsFromSchema(schemaRoot);
		}

		return schemaTagsMap;
	}

	private static ConcurrentHashMap<String, String> getTagMappingsFromSchema(Resource schemaResource) {
		ConcurrentHashMap<String, String> tagMappings = new ConcurrentHashMap<>();
		if (schemaResource == null) return tagMappings;

		Deque<Resource> stack = new ArrayDeque<>();
		stack.push(schemaResource);
		Resource jcrContent = schemaResource.getChild("jcr:content");
		if (jcrContent != null) stack.push(jcrContent);

		while (!stack.isEmpty()) {
			Resource r = stack.pop();
			for (Resource c : r.getChildren()) stack.push(c);

			ValueMap vm = r.getValueMap();
			String innerRt  = vm.get("resourceType", String.class); // e.g. cq/.../tagfield
			String metaType = vm.get("metaType", String.class);

			boolean isTagField = (innerRt != null && innerRt.contains("/tagfield"))
					|| (metaType != null && "tags".equalsIgnoreCase(metaType));
			if (!isTagField) continue;

			String name = vm.get("name", String.class); // ./jcr:content/metadata/caf:studio
			if (name == null) continue;
			int i = name.lastIndexOf("/metadata/");
			if (i < 0) continue;
			String property = name.substring(i + "/metadata/".length());

			// Gather allowed roots
			List<String> roots = new ArrayList<>();
			Object rootPathObj = vm.get("rootPath");
			if (rootPathObj instanceof String) {
				String rp = (String) rootPathObj;
				if (!rp.isBlank()) roots.add(normalizeRoot(rp));
			} else if (rootPathObj instanceof String[]) {
				for (String rp : (String[]) rootPathObj) {
					if (rp != null && !rp.isBlank()) roots.add(normalizeRoot(rp));
				}
			}
			String[] namespaces = vm.get("namespaces", String[].class);
			if (namespaces != null) {
				for (String ns : namespaces) {
					if (ns != null && !ns.isBlank()) roots.add(normalizeRoot(ns));
				}
			}

			// Dedupe and store
			for (String root : roots.stream().map(SchemaHelpers::stripTrailingSlash).distinct().collect(Collectors.toList())) {
				tagMappings.put(root, property);
			}
		}
		return tagMappings;
	}

	private static String normalizeRoot(String rootOrNs) {
		String v = (rootOrNs == null) ? "" : rootOrNs.trim();
		if (v.isEmpty()) return "";
		if (v.startsWith("/")) return stripTrailingSlash(v);
		// namespace (e.g., "caf-tags" or "studio")
		return stripTrailingSlash(TAGS_BASE + "/" + v);
	}

	private static String stripTrailingSlash(String s) {
		return s == null ? "" : s.replaceAll("/+$", "");
	}

	/** Find schema assigned to a folder or asset path */
	private static String findSchemaPathForAsset(String assetOrFolderPath, ResourceResolver serviceResourceResolver) {
		Resource cur = serviceResourceResolver.getResource(assetOrFolderPath);
		while (cur != null) {
			Resource content = cur.getChild("jcr:content");
			if (content != null) {
				String schema = content.getValueMap().get("metadataSchema", String.class);
				if (schema != null && !schema.isBlank()) return schema;
			}
			cur = cur.getParent();
		}
		return null;
	}

	private static final class SchemaHelpers {
		static String stripTrailingSlash(String s) { return s == null ? "" : s.replaceAll("/+$", ""); }
	}
}

