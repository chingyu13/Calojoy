import { Creature, type CreatureProps } from './Creature'

/** The creature placed on a page (block-level, `calojoy-mascot` for layout hooks). */
export function Mascot({ className = '', ...props }: CreatureProps) {
  return <Creature {...props} className={`calojoy-mascot ${className}`} />
}
