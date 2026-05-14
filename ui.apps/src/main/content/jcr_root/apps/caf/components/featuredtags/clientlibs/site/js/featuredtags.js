$(document).ready(function() {
    const propertyvalues = 'propertyvalues';

    // set preferences link
    $('.no-access-to-default-featured-assets a').attr('href', '/content/asset-share-commons/' + cafGetLocale() + '/my-preferences.html');

    // set search links
    $('.caf-facet-search-link').each(function () {
        const tagvalue = $(this).attr('data-caf-tag-value');

        const tag = $(`[value='${tagvalue}']`);

        if (tag) {
            const fieldname_values = tag.attr('name');
            if (fieldname_values) {
                const fieldname = fieldname_values.substring(0, fieldname_values.indexOf(propertyvalues) + propertyvalues.length);
                const fieldname_property = fieldname + '.property';
                const fieldname_operation = fieldname + '.operation';

                const tagproperty = tag.attr('data-caf-tag-property');

                const url = './' + cafGetLocale() + '/search.html?' + fieldname_property + '=' + tagproperty + '\n'
                    + '&' + fieldname_operation + '=equals' + '\n'
                    + '&' + fieldname_values + '=' + tagvalue
                    + '&tid=' + tagvalue;

                $(this).attr('href', url);
                $(this).parent().find('.featured-a').attr('href', url);

                $(this).click(function(e) {
                    showCAFLoader(); // in caf base clientlib

                    // set cookies for search results component datalayer.js to retrieve
                    setCookie('a1', 'home');
                    setCookie('a2', getTagType(tagvalue));
                });

                $(this).parent().find('.featured-a').click(function(e) {
                    showCAFLoader(); // in caf base clientlib
                });
            }
        }
    });

    function getTagType(tagvalue) {
        if (tagvalue.indexOf(':ip-family') !== -1) {
            return 'ip-family';
        }

        if (tagvalue.indexOf(':property') !== -1) {
            return 'property';
        }

        if (tagvalue.indexOf(':asset-type') !== -1) {
            return 'asset-type';
        }
    }

});