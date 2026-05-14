
$(function () {
    'use strict';

    $('.addLink p').each(function (index, value) {
        var baseUrl = window.location.href.substring(0, window.location.href.indexOf("/asset-share-commons/") + 23) + "/search.html?fulltext=";

        var searchText = $(this).text().trim();
        var quotedSearchText = '"' + searchText + '"'; // wrap in quotes

        $(this).html('<a href="' + baseUrl + encodeURIComponent(quotedSearchText) + '">' + $(this).html() + '</a>');

        $(this).find('a').click(function () {
            showCAFLoader();
        });
    });
});
