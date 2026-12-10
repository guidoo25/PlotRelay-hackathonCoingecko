import { Column, Entity, PrimaryColumn } from 'typeorm';

@Entity('visualizations')
export class Visualization {
  @PrimaryColumn({ type: 'varchar', length: 80 })
  id!: string;

  @Column({ type: 'varchar', length: 120 })
  label!: string;

  @Column({ type: 'varchar', length: 120 })
  labelEn!: string;

  @Column({ type: 'varchar', length: 32, default: 'rive' })
  engine!: string;

  @Column({ type: 'varchar', length: 32, default: 'wallet' })
  scope!: string;

  @Column({ type: 'varchar', length: 48 })
  category!: string;

  @Column({ type: 'varchar', length: 160 })
  dataSource!: string;

  @Column({ type: 'jsonb', default: () => "'[]'" })
  bestForWalletTypes!: string[];

  @Column({ type: 'jsonb', default: () => "'[]'" })
  supportedTokenTypes!: string[];

  @Column({ type: 'jsonb', default: () => "'[]'" })
  supportedSizes!: string[];

  @Column({ type: 'varchar', length: 16, default: '4x2' })
  recommendedSize!: string;

  @Column({ type: 'int', default: 4 })
  maxSlots!: number;

  @Column({ type: 'boolean', default: true })
  aiSelectable!: boolean;

  @Column({ type: 'text' })
  purpose!: string;

  @Column({ type: 'text' })
  usageExample!: string;

  @Column({ type: 'varchar', length: 255 })
  assetUrl!: string;

  @Column({ type: 'varchar', length: 255 })
  thumbnailUrl!: string;

  @Column({ type: 'boolean', default: false })
  inAppEditor!: boolean;

  @Column({ type: 'int', default: 100 })
  sortOrder!: number;
}
