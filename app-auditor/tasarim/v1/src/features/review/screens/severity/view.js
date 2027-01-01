registerScreen('severity', () =>
  sheet(
    message('severity'),
    '<p>' +
      message('severity_help') +
      '</p><div class="choices">' +
      ['low', 'medium', 'high', 'critical']
        .map((level, i) =>
          actionButton(
            'level:' + level,
            '<span class="bars" aria-hidden="true">' +
              '<i></i>'.repeat(i + 1) +
              '</span>' +
              message('severity_' + level) +
              (draft.level === level ? icon('check') : ''),
            '',
            draft.level === level ? 'choice selected' : 'choice',
          ),
        )
        .join('') +
      '</div>',
    '',
    'sliders-horizontal',
  ));
