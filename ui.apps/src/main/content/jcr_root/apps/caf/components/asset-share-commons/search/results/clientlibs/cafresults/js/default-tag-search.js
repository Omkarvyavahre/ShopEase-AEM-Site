$(document).ready(function() {

    // if a "tag=" value is in the querystring, trigger a new search by finding
    // and clicking the tag's section and the tag checkbox itself
    const params = new Proxy(new URLSearchParams(window.location.search), {
        get: (searchParams, prop) => searchParams.get(prop),
    });
    let tagValue = params.tag;

    if (null !== tagValue) {
        let tagValueDiv = $(".caf-facet input[value='" + tagValue + "']");
        let parentTagValueDiv = tagValueDiv.parent().parent().parent().parent().parent();

        parentTagValueDiv.find(".title").addClass("active");
        parentTagValueDiv.find(".content").addClass("active");

        tagValueDiv.click();
    }

});
