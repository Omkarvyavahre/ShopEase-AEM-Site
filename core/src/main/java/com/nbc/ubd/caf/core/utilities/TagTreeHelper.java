package com.nbc.ubd.caf.core.utilities;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import org.apache.sling.api.resource.ResourceResolver;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Helper to build a nested tag tree JSON for specific tag roots and group labels.
 */
public final class TagTreeHelper implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String DEFAULT_CHARSET = "UTF-8";

    public static String GetCAFTagsAsJson(ResourceResolver serviceResourceResolver) {

        TagManager tagManager = serviceResourceResolver.adaptTo(TagManager.class);

        // Resolve the root tag by path
        String rootPath = "/content/cq:tags/caf-tags";
        assert tagManager != null;
        Tag rootTag = tagManager.resolve(rootPath);

        // Namespace root is /content/cq:tags/<namespace>
        String nsRootPath = getNamespaceRootPath(rootTag.getPath());
        TagNode dto = toDto(rootTag, nsRootPath);

        return new Gson().toJson(dto);
    }

    private static TagNode toDto(Tag tag, String nsRootPath) {
        TagNode node = new TagNode();
        node.name = tag.getTitle();
        node.value = relativize(tag.getPath(), nsRootPath);
        Iterator<Tag> children = tag.listChildren();
        while (children.hasNext()) {
            node.tags.add(toDto(children.next(), nsRootPath));
        }

        // If no children, set to null so Gson omits it
        if (node.tags.isEmpty()) {
            node.tags = null;
        }

        return node;
    }

    private static String relativize(String absolutePath, String basePath) {
        if (absolutePath == null || basePath == null) return absolutePath;
        if (!absolutePath.startsWith(basePath)) return absolutePath;
        String rel = absolutePath.substring(basePath.length());
        if (rel.startsWith("/")) rel = rel.substring(1);
        return rel.replace(":", "/"); // ensure value is clean like "ip-family/fast-and-furious"
    }

    private static String getNamespaceRootPath(String tagPath) {
        // Expecting /content/cq:tags/<namespace>/...
        String[] parts = tagPath.split("/");
        // parts[0] is "", [1]="content", [2]="cq:tags", [3]=namespace
        if (parts.length >= 4) {
            return "/content/cq:tags/" + parts[3];
        }
        // Fallback to /content/cq:tags
        return "/content/cq:tags";
    }

    private static final class TagNode {
        @SerializedName("name")
        String name;

        @SerializedName("value")
        String value;

        @SerializedName("tags")
        List<TagNode> tags = new ArrayList<>();
    }
}
