
$(document).ready(function() {
    $('.cmp-details-title a[data-asset-share-id="return-link"]').click(function(e) {
        e.preventDefault();
        e.stopPropagation();
        window.history.back();
    });

    document.title = $('.asset-title').text();
});
