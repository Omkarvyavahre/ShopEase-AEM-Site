function setResultsTitleBar() {

    // populate search bar component's title area
    const showTitle = $('#resultant-cards .has-results-title');

    if (showTitle) {
        $('.results-title-bar').text($(showTitle).text());
    }
    else {
        $('.results-title-bar').text('');
    }
}

$(document).ready(function() {

    setResultsTitleBar();

});