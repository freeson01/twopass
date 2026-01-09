// 사용자 관리 페이지 초기화
(function() {
  document.addEventListener('DOMContentLoaded', function() {
    var selects = document.querySelectorAll('select.jenkins-select[data-current-value]');
    
    selects.forEach(function(select) {
      var currentValue = select.getAttribute('data-current-value');
      
      if (currentValue && currentValue !== 'null' && currentValue !== '' && currentValue !== 'undefined') {
        select.value = currentValue;
      } else {
        select.value = '';
      }
    });
  });
})();

