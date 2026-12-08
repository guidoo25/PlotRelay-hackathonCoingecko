import { Injectable, OnModuleInit } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { DataSource, Repository } from 'typeorm';
import { Visualization } from './visualization.entity';
import { VISUALIZATIONS_SEED } from './visualizations.seed';

export type ContextFilter = {
  walletType?: string;
  tokenType?: string;
  category?: string;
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
        category varchar(48) NOT NULL,
        "dataSource" varchar(160) NOT NULL,
        "bestForWalletTypes" jsonb NOT NULL DEFAULT '[]'::jsonb,
        "supportedTokenTypes" jsonb NOT NULL DEFAULT '[]'::jsonb,
        purpose text NOT NULL,
        "usageExample" text NOT NULL,
        "assetUrl" varchar(255) NOT NULL,
        "thumbnailUrl" varchar(255) NOT NULL,
        "inAppEditor" boolean NOT NULL DEFAULT false,
        "sortOrder" int NOT NULL DEFAULT 100
      )
    `);
    await this.repo.upsert(VISUALIZATIONS_SEED, ['id']);
  }

  async listCatalog() {
    const rows = await this.repo.find({ order: { sortOrder: 'ASC', id: 'ASC' } });
    return rows.map((v) => ({
      id: v.id,
      label: v.label,
      labelEn: v.labelEn,
      engine: v.engine,
      category: v.category,
      dataSource: v.dataSource,
      bestForWalletTypes: v.bestForWalletTypes,
      supportedTokenTypes: v.supportedTokenTypes,
      purpose: v.purpose,
      usageExample: v.usageExample,
      assetUrl: v.assetUrl,
      thumbnailUrl: v.thumbnailUrl,
      inAppEditor: v.inAppEditor,
    }));
  }

  async listContext(filter: ContextFilter = {}) {
    let rows = await this.repo.find({ order: { sortOrder: 'ASC', id: 'ASC' } });
    if (filter.category) {
      rows = rows.filter((v) => v.category === filter.category);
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
    return rows;
  }
}
