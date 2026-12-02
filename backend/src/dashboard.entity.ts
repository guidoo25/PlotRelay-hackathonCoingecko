import { Column, CreateDateColumn, Entity, PrimaryGeneratedColumn } from 'typeorm';
import type { PanelSpec } from './panel.dto';

@Entity('dashboard')
export class Dashboard {
  @PrimaryGeneratedColumn('uuid') id!: string;
  @Column() title!: string;
  @Column({ type: 'jsonb' }) spec!: PanelSpec;
  @Column({ type: 'text', select: false }) ownerHash!: string;
  @Column({ type: 'uuid', nullable: true }) originalId!: string | null;
  @Column({ type: 'timestamptz', nullable: true }) publishedAt!: Date | null;
  @CreateDateColumn() createdAt!: Date;
}
