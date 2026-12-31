import {profilePanel} from './profile-panel.js';
import {showGraphics} from './graphics-state.js';
import {comparison} from './comparison.js';

// Load the reports and their styles only for opted-in sessions.
for (const name of ['profile-panel','graphics-state','comparison']) {
  const link = document.createElement('link');
  link.rel = 'stylesheet';
  link.href = new URL('./' + name + '.css',import.meta.url).href;
  document.head.append(link);
}

export function profileTools(reveal) {
  const get = id => document.getElementById(id);
  const panel = profilePanel(get('metrics'),reveal);
  const versions = comparison(get('comparison'));
  const graphics = get('graphicsState');
  return {
    clear() {
      panel.clear();
      versions.clear();
      graphics.replaceChildren();
      get('graphicsPanel').hidden = true;
    },
    show(data, engine, viewport, source) {
      for (const group of [data.report.resources,data.report.procedures,data.report.operators]) {
        for (const row of group) row.line = row.offset < 0 ? 0 : source.line(source.toEditor(row.offset));
      }
      for (const box of data.report.objects ?? [])
        box[6] = box[1]<0 ? 0 : source.line(source.toEditor(box[1]));
      const current = {svg:data.svg, step:data.step, report:data.report, engine, viewport,
        complete:!data.next && !data.failure};
      panel.update(current);
      versions.update(current);
      showGraphics(graphics, data.graphics, viewport);
      get('graphicsPanel').hidden = false;
    }
  };
}
