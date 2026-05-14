$(document).ready(function() {
    $('.caf-collection a').on('click', function(e) {
       let phrases = [
           'Gathering data',
           'Retrieving collections',
           'Almost there'
       ];

       showCAFLoader(phrases);
    });
});