
/*global jQuery: false */

jQuery((function($) {
    "use strict";

    (function() {
        $('.cmp-details-image .cmp-details-image__image[data-asset-share-fallback]').on('error', function() {
            var element = $(this),
                fallback = element.data('asset-share-fallback');

            element.removeAttr('data-asset-share-fallback').attr('src', fallback);
        });
    }());

}(jQuery)));