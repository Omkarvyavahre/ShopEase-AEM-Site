
$(function () {
    'use strict';

    /** Update case-sensitivity property according to selected option */

    $('.cmp-search-sort input[name="orderby"]').on('change', function() {
        var propertyName = $(this).val(),
            isCaseSensitive = $('.cmp-search-sort [data-value="' + propertyName + '"]').is('[data-asset-share-sort-case-sensitive]');

        $('.cmp-search-sort input[name="orderby.case"]').val(isCaseSensitive ? null : "ignore");
    });
});