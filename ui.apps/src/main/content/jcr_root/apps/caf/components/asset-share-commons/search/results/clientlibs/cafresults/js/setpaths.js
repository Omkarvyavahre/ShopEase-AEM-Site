function setPaths() {

    const pathsVar = 'paths';
    const urlParams = new URLSearchParams(window.location.search);
    const param_paths = urlParams.get(pathsVar);

    if (param_paths !== null) {
        let form = $(".results-form")[0];
        $('<input>').attr({
            type: 'hidden',
            name: pathsVar,
            value: param_paths,
            form: form.id,
            id: 'caf-search-paths'
        }).appendTo(form);

        $("#caf-search-paths").attr("data-asset-share-id", "paths");
        $("#caf-search-paths").attr("data-asset-share-search-actions", "all");
    }
}

$(document).ready(function() {

    setPaths();

});
