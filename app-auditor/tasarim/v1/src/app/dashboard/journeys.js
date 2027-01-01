const journeyFilters={query:'',group:'',scroll:0};
function rememberJourneyFilters(){
  journeyFilters.query=$('#flowQuery').value;
  journeyFilters.group=$('#flowGroup').value;
  journeyFilters.scroll=$('.kit').scrollTop;
}
function restoreJourneyFilters(){
  $('#flowQuery').value=journeyFilters.query;
  $('#flowGroup').value=journeyFilters.group;
  filterFlows();
  $('.kit').scrollTop=journeyFilters.scroll;
}
const journeyRoutes = [
  {
    "key": "journey.archive",
    "ids": [
      "archive",
      "create"
    ],
    "starts": [
      [
        "archive/1",
        "start.archive.1"
      ],
      [
        "create/2",
        "start.create.2"
      ]
    ]
  },
  {
    "key": "journey.dashboard",
    "ids": [
      "dashboard",
      "topics"
    ],
    "starts": [
      [
        "control/7",
        "start.control.7"
      ],
      [
        "create/7",
        "start.create.7"
      ]
    ]
  },
  {
    "key": "journey.search",
    "ids": [
      "search",
      "planned"
    ],
    "starts": [
      [
        "search/3",
        "start.search.3"
      ],
      [
        "topics/2",
        "start.topics.2"
      ]
    ]
  },
  {
    "key": "journey.scope",
    "ids": [
      "scope",
      "control",
      "severity"
    ],
    "starts": [
      [
        "scope/0",
        "start.scope.0"
      ],
      [
        "control/22",
        "start.control.22"
      ]
    ]
  },
  {
    "key": "journey.result",
    "ids": [
      "result"
    ],
    "starts": [
      [
        "result/8",
        "start.result.8"
      ],
      [
        "scope/5",
        "start.scope.5"
      ]
    ]
  },
  {
    "key": "journey.report",
    "ids": [
      "report",
      "reset",
      "delete"
    ],
    "starts": [
      [
        "report/4",
        "start.report.4"
      ],
      [
        "reset/3",
        "start.reset.3"
      ],
      [
        "delete/3",
        "start.delete.3"
      ]
    ]
  },
  {
    "key": "journey.scale",
    "ids": [
      "scale"
    ],
    "starts": [
      [
        "scale/1",
        "start.scale.1"
      ]
    ]
  }
];
function journeys() {
  const groups = journeyRoutes.map(({key,ids})=>[studioCopy[key+'.title'],studioCopy[key+'.hint'],ids]);
  const paths = journeyRoutes.map(({starts})=>starts.map(([id,key])=>[id,studioCopy[key]]));
  return (
    studioCopy.journeyIntro +
    studioCopy.journeyTools +
    groups.map(([name],i)=>'<option value="'+i+'">'+esc(name)+'</option>').join('') +
    '</select>' + studioButton('clearFlows',studioCopy.flowReset,'x') + '</div>' +
    '<div id="flowCount" role="status">' + studioCount(stateCount,'stateCount') + '</div>' +
    groups
      .map(
        ([name, hint, ids],index) =>
          '<article data-flow="' + index + '"><h2>' +
          name +
          '</h2><p>' +
          hint +
          '</p><div class="flowStarts">' + paths[index].map(([id,label]) =>
            studioButton('guide:' + id,label,'arrow-right')).join('') + '</div>' +
          ids
            .map((id) => {
              const item = registry.find((r) => r.id === id);
              return (
                '<h3>' +
                item.label +
                '</h3><div class="journey">' +
                item.states
                  .map(
                    (label, i) => {
                      const row = exportRows.find(r=>r.screen===id && r.variant===i);
                      return '<button data-ui="sample:' +
                      id +
                      '/' +
                      i +
                      '">' +
                      '<span class="mono">' + row.id + '</span>' + esc(label) +
                      icon('arrow-up-right', 15) +
                      '</button>';
                    },
                  )
                  .join('') +
                '</div>'
              );
            })
            .join('') +
          '</article>',
      )
      .join('') +
    '</div></main>'
  );
}

function filterFlows(){
  const term = $('#flowQuery').value.trim().toLocaleLowerCase(lang);
  const group = $('#flowGroup').value;
  let count = 0;
  for (const article of document.querySelectorAll('[data-flow]')) {
    let visible = false;
    for(const list of article.querySelectorAll('.journey')){
      const heading=list.previousElementSibling;
      const context=article.querySelector('h2').textContent+' '+heading.textContent;
      let matches=0;
      for(const button of list.querySelectorAll('button')){
        const eligible=!group || group===article.dataset.flow;
        button.hidden=!eligible || !(context+' '+button.textContent).toLocaleLowerCase(lang).includes(term);
        if(!button.hidden) matches++;
      }
      count+=matches;
      visible ||= matches>0;
      list.hidden=heading.hidden=!matches;
    }
    article.hidden=!visible;
  }
  $('#flowCount').textContent = count ? studioCount(count,'stateCount') : studioCopy.noFlows;
}
