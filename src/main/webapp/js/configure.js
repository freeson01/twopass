function toggleOtpOptions(enabled) {
  var otpOptions = document.getElementById('otpOptions');
  if (enabled) {
    otpOptions.style.display = '';
    var emailRadio = document.getElementById('otpMethod_email');
    var mobileRadio = document.getElementById('otpMethod_mobile');
    if (emailRadio && emailRadio.checked) {
      toggleEmailOptions(true);
      toggleMobileOptions(false);
    } else if (mobileRadio && mobileRadio.checked) {
      toggleEmailOptions(false);
      toggleMobileOptions(true);
    }
  } else {
    otpOptions.style.display = 'none';
  }
}

function toggleEmailOptions(show) {
  var emailOptions = document.getElementById('emailOptions');
  if (emailOptions) {
    emailOptions.style.display = show ? '' : 'none';
  }
}

function toggleMobileOptions(show) {
  var mobileOptions = document.getElementById('mobileOptions');
  if (mobileOptions) {
    mobileOptions.style.display = show ? '' : 'none';
  }
}

function toggleHelp(helpId) {
  var helpElement = document.getElementById(helpId);
  if (helpElement.style.display === 'none' || helpElement.style.display === '') {
    helpElement.style.display = 'block';
  } else {
    helpElement.style.display = 'none';
  }
}

// 폼 제출 시 이메일 필드 검증
(function() {
  var configForm = document.querySelector('form[name="config"]');
  var emailErrorDiv = document.getElementById('email-error');
  var emailInput = document.getElementById('freeVersionEmailAddress');
  var emailRadio = document.getElementById('otpMethod_email');
  
  if (!configForm) return;
  
  // 에러 메시지 표시 함수
  var showEmailError = function(message) {
    if (emailErrorDiv && emailInput) {
      emailErrorDiv.innerHTML = '<div class="error jenkins-!-margin-bottom-2" style="margin-top: 10px;">' + message + '</div>';
      emailErrorDiv.style.display = 'block';
      emailInput.focus();
    }
  };
  
  // 에러 메시지 숨기기 함수
  var hideEmailError = function() {
    if (emailErrorDiv) {
      emailErrorDiv.style.display = 'none';
      emailErrorDiv.innerHTML = '';
    }
  };
  
  // 이메일 입력 시 에러 메시지 숨기기
  if (emailInput) {
    emailInput.addEventListener('input', function() {
      hideEmailError();
    });
  }
  
  // 이메일 필드 검증 함수 (공통)
  var validateEmailField = function() {
    // 이메일 입력 필드가 존재하고 Email OTP가 선택된 경우에만 검증
    // (이메일 입력 필드가 존재한다는 것은 무료 버전이고 Email OTP일 때만 표시됨)
    if (emailInput && emailRadio && emailRadio.checked) {
      var emailValue = emailInput.value ? emailInput.value.trim() : '';
      if (emailValue === '') {
        showEmailError('Email is required.');
        return false;
      }
    }
    hideEmailError();
    return true;
  };
  
  // 페이지 로드 시 이메일 필드 검증
  window.addEventListener('DOMContentLoaded', function() {
    var twoPassCheckbox = document.getElementById('twoPassEnabled');
    if (twoPassCheckbox) {
      toggleOtpOptions(twoPassCheckbox.checked);
      
      // TwoPass Enable 체크박스 이벤트 리스너
      twoPassCheckbox.addEventListener('change', function() {
        toggleOtpOptions(this.checked);
      });
    }
    
    // OTP Method 라디오 버튼 이벤트 리스너
    var emailRadio = document.getElementById('otpMethod_email');
    var mobileRadio = document.getElementById('otpMethod_mobile');
    
    if (emailRadio) {
      emailRadio.addEventListener('change', function() {
        if (this.checked) {
          toggleEmailOptions(true);
          toggleMobileOptions(false);
        }
      });
    }
    
    if (mobileRadio) {
      mobileRadio.addEventListener('change', function() {
        if (this.checked) {
          toggleEmailOptions(false);
          toggleMobileOptions(true);
        }
      });
    }
    
    // Help 아이콘 클릭 이벤트 리스너
    var helpIcons = document.querySelectorAll('.help-icon[data-help-id]');
    helpIcons.forEach(function(icon) {
      icon.addEventListener('click', function() {
        var helpId = this.getAttribute('data-help-id');
        if (helpId) {
          toggleHelp(helpId);
        }
      });
    });
    
    // 페이지 로드 시 이메일 입력란이 비어있으면 에러 메시지 표시
    validateEmailField();
  });
  
  // 폼 제출 이벤트 리스너
  configForm.addEventListener('submit', function(e) {
    if (!validateEmailField()) {
      e.preventDefault();
      e.stopPropagation();
      return false;
    }
  }, false);
})();

