import { Injectable, OnModuleInit } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { DataSource, Repository } from 'typeorm';
import { Visualization } from './visualization.entity';
import { VISUALIZATIONS_SEED } from './visualizations.seed';

export type ContextFilter = {
  walletType?: string;
  tokenType?: string;
  category?: string;
  scope?: string;
  size?: string;
  aiSelectable?: string;
  inAppEditor?: string;
};

@Injectable()
export class VisualizationsService implements OnModuleInit {
  constructor(
    @InjectRepository(Visualization)
    private readonly repo: Repository<Visualization>,
    private readonly dataSource: DataSource,
  ) {}

  async onModuleInit() {
    await this.dataSource.query(`
      CREATE TABLE IF NOT EXISTS visualizations (
        id varchar(80) PRIMARY KEY,
        label varchar(120) NOT NULL,
        "labelEn" varchar(120) NOT NULL,
        engine varchar(32) NOT NULL DEFAULT 'rive',
        scope varchar(32) NOT NULL DEFAULT 'wallet',
        category varchar(48) NOT NULL,
        "dataSource" varchar(160) NOT NULL,
        "bestForWalletTypes" jsonb NOT NULL DEFAULT '[]'::jsonb,
        "supportedTokenTypes" jsonb NOT NULL DEFAULT '[]'::jsonb,
        "supportedSizes" jsonb NOT NULL DEFAULT '[]'::jsonb,
        "recommendedSize" varchar(16) NOT NULL DEFAULT '4x2',
        "maxSlots" int NOT NULL DEFAULT 4,
        "aiSelectable" boolean NOT NULL DEFAULT true,
        purpose text NOT NULL,
        "usageExample" text NOT NULL,
        "assetUrl" varchar(255) NOT NULL,
        "thumbnailUrl" varchar(255) NOT NULL,
        "inAppEditor" boolean NOT NULL DEFAULT false,
        "sortOrder" int NOT NULL DEFAULT 100
      )
    `);
    const cols: { column_name: string }[] = await this.dataSource.query(
      `SELECT column_name FROM information_schema.columns WHERE table_name = 'visualizations'`,
    );
    const colNames = new Set(cols.map((c) => c.column_name));
    if (
      !colNames.has('scope') ||
      !colNames.has('supportedSizes') ||
      !colNames.has('recommendedSize') ||
      !colNames.has('maxSlots') ||
      !colNames.has('aiSelectable')
    ) {
      await this.dataSource.query(`
        ALTER TABLE visualizations
          ADD COLUMN IF NOT EXISTS scope varchar(32) NOT NULL DEFAULT 'wallet',
          ADD COLUMN IF NOT EXISTS "supportedSizes" jsonb NOT NULL DEFAULT '[]'::jsonb,
          ADD COLUMN IF NOT EXISTS "recommendedSize" varchar(16) NOT NULL DEFAULT '4x2',
          ADD COLUMN IF NOT EXISTS "maxSlots" int NOT NULL DEFAULT 4,
          ADD COLUMN IF NOT EXISTS "aiSelectable" boolean NOT NULL DEFAULT true
      `);
    }
    await this.repo.upsert(VISUALIZATIONS_SEED, ['id']);
  }

  private serialize(v: Visualization) {
    return {
      id: v.id,
      sortOrder: v.sortOrder,
      label: v.label,
      labelEn: v.labelEn,
      engine: v.engine,
      scope: v.scope,
      category: v.category,
      dataSource: v.dataSource,
      bestForWalletTypes: v.bestForWalletTypes,
      supportedTokenTypes: v.supportedTokenTypes,
      supportedSizes: v.supportedSizes,
      recommendedSize: v.recommendedSize,
      maxSlots: v.maxSlots,
      aiSelectable: v.aiSelectable,
      purpose: v.purpose,
      usageExample: v.usageExample,
      assetUrl: v.assetUrl,
      thumbnailUrl: v.thumbnailUrl,
      inAppEditor: v.inAppEditor,
    };
  }

  async listCatalog() {
    const rows = await this.repo.find({ order: { sortOrder: 'ASC', id: 'ASC' } });
    return rows.map((v) => this.serialize(v));
  }

  async listContext(filter: ContextFilter = {}) {
    let rows = await this.repo.find({ order: { sortOrder: 'ASC', id: 'ASC' } });
    if (filter.aiSelectable === 'false') {
      rows = rows.filter((v) => !v.aiSelectable);
    } else if (filter.aiSelectable !== 'all') {
      rows = rows.filter((v) => v.aiSelectable);
    }
    if (filter.category) {
      rows = rows.filter((v) => v.category === filter.category);
    }
    if (filter.scope) {
      rows = rows.filter((v) => v.scope === filter.scope);
    }
    if (filter.size) {
      rows = rows.filter((v) => v.supportedSizes.includes(filter.size!));
    }
    if (filter.walletType) {
      rows = rows.filter(
        (v) => v.bestForWalletTypes.includes(filter.walletType!) || v.bestForWalletTypes.includes('all'),
      );
    }
    if (filter.tokenType) {
      rows = rows.filter((v) => v.supportedTokenTypes.includes(filter.tokenType!));
    }
    if (filter.inAppEditor === 'true') {
      rows = rows.filter((v) => v.inAppEditor);
    } else if (filter.inAppEditor === 'false') {
      rows = rows.filter((v) => !v.inAppEditor);
    }
    return rows.map((v) => this.serialize(v));
  }
}
