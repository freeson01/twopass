// 라이선스 관리 페이지 초기화
(function() {
  var licenseButtons = document.getElementById('license-buttons');
  var errorDiv = document.getElementById('license-key-error');
  var isEditing = false;
  
  if (!licenseButtons) {
    return;
  }
  
  // 오류 메시지 표시 함수
  var showError = function(message) {
    if (errorDiv) {
      errorDiv.innerHTML = '<div class="error jenkins-!-margin-bottom-2">' + message + '</div>';
      errorDiv.style.display = 'block';
    }
  };
  
  // 오류 메시지 숨기기 함수
  var hideError = function() {
    if (errorDiv) {
      errorDiv.style.display = 'none';
      errorDiv.innerHTML = '';
    }
  };
  
  // Save 버튼 클릭 시 빈값 체크
  var licenseForm = document.querySelector('form[name="licenseForm"]');
  if (licenseForm) {
    licenseForm.addEventListener('submit', function(e) {
      var saveBtn = e.submitter;
      if (saveBtn && (saveBtn.name === 'save' || saveBtn.value === 'Save License')) {
        var hiddenPassword = document.querySelector('.hidden-password');
        if (hiddenPassword) {
          var input = hiddenPassword.querySelector('input[name="licenseKey"]');
          if (input) {
            var value = input.value ? input.value.trim() : '';
            if (value === '') {
              e.preventDefault();
              e.stopPropagation();
              showError('Password is required');
              input.focus();
              return false;
            }
          }
        }
        hideError();
      }
    }, false);
  }
  
  // Change Password 버튼 클릭 감지 (이벤트 위임)
  document.addEventListener('click', function(e) {
    var target = e.target;
    if (!target) return;
    
    var button = target;
    if (target.tagName !== 'BUTTON') {
      button = target.closest('button');
    }
    
    if (!button) return;
    
    var btnText = (button.textContent || button.innerText || '').trim();
    if (btnText === 'Change Password' || btnText.includes('Change Password')) {
      if (licenseButtons) {
        isEditing = true;
        licenseButtons.setAttribute('style', 'display: block !important;');
        hideError();
        
        var hiddenPassword = document.querySelector('.hidden-password');
        if (hiddenPassword) {
          var input = hiddenPassword.querySelector('input[name="licenseKey"]');
          if (input) {
            input.removeAttribute('readonly');
            input.removeAttribute('disabled');
            input.value = "";
            input.focus();
          }
        }
      }
    }
  }, false);
})();

