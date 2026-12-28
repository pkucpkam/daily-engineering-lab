import { loadCurriculum, loadPlan } from '../../content.ts'

export default {
  watch: ['../../../../CURRICULUM.md', '../../../../STUDY-PLAN.md'],
  load: () => ({ ...loadCurriculum(), ...loadPlan() }),
}
