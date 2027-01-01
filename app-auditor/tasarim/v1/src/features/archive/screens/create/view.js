registerScreen('create', () =>
  top(message(editInfo ? 'editInfo' : 'new_audit'), actionButton('back', message('cancel'), '', 'text-btn')) +
  body(
    '<div class="stack">' +
      (editInfo ? '' : advisory('MASVS-STORAGE', t('common.new_help'), 'layers')) +
      ['target', 'reviewer']
        .map((k, i) => {
          const invalid = error.startsWith('empty_') && !form[k].trim();
          return (
            '<label class="field">' +
            message(k) +
            '<input autocomplete="off" id="' +
            k +
            '" maxlength="' +
            [150, 80][i] +
            '" value="' +
            esc(form[k]) +
            '" placeholder="' +
            message(i ? 'exampleReviewer' : 'exampleTarget') +
            '" aria-invalid="' +
            invalid +
            '"' +
            (invalid ? ' aria-describedby="' + k + '-error"' : '') +
            '>' +
            (invalid ? '<small class="red" id="' + k + '-error">' + message('empty_' + k) + '</small>' : '') +
            '</label>'
          );
        })
        .join('') +
      (!overlay && ['writeFail', 'save_error'].includes(error) ? alertBox(error) : '') +
      '<small>' +
      t('common.demo') +
      '</small></div>',
    actionButton(
      'start',
      message(
        error === 'writeFail' || error === 'save_error'
          ? 'retryWrite'
          : editInfo
            ? 'updateAnswer'
            : 'begin',
      ),
      'arrow-right',
    ),
  ));
