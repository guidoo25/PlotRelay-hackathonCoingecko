import { Injectable, NotFoundException, UnauthorizedException } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { createHash } from 'node:crypto';
import { IsNull, Not, Repository } from 'typeorm';
import { Dashboard } from './dashboard.entity';
import { SavePanel } from './panel.dto';

export function owner(authorization?: string) {
  const token = authorization?.match(/^Bearer ([a-f0-9]{64})$/i)?.[1];
  if (!token) throw new UnauthorizedException();
  return createHash('sha256').update(token).digest('hex');
}

@Injectable()
export class PanelsService {
  constructor(@InjectRepository(Dashboard) private readonly panels: Repository<Dashboard>) {}

  async create(input: SavePanel, ownerHash: string, originalId: string | null = null) {
    const row = await this.panels.save(this.panels.create({ ...input, ownerHash, originalId }));
    return this.panels.findOneByOrFail({ id: row.id });
  }

  feed() {
    return this.panels.find({ where: { publishedAt: Not(IsNull()) }, order: { publishedAt: 'DESC', id: 'ASC' }, take: 50 });
  }

  async read(id: string, ownerHash?: string) {
    const visible = { id, publishedAt: Not(IsNull()) };
    const row = await this.panels.findOneBy(ownerHash ? [visible, { id, ownerHash }] : visible);
    if (!row) throw new NotFoundException();
    return row;
  }

  async save(id: string, ownerHash: string, input: SavePanel) {
    const result = await this.panels.update({ id, ownerHash }, input);
    if (!result.affected) throw new NotFoundException();
    return this.read(id, ownerHash);
  }

  async publish(id: string, ownerHash: string) {
    await this.panels.update({ id, ownerHash, publishedAt: IsNull() }, { publishedAt: new Date() });
    const row = await this.panels.findOneBy({ id, ownerHash });
    if (!row) throw new NotFoundException();
    return row;
  }
}
