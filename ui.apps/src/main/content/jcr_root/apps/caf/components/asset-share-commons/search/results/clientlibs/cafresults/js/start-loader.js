function startResultsLoader() {
    let phrases = [
        'Preparing results',
        'Gathering data',
        'Checking watermark rules',
        'Please wait'
    ];

    showCAFLoader(phrases);
}

startResultsLoader();

$(document).ready(function() {
   $('.remove-from-usercollection').on('click', function() {
       let phrases = [
           'Removing from collection',
           'Please wait'
       ];

       showCAFLoader(phrases);
   });
});