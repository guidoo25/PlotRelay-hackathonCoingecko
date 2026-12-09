import { BadRequestException, Body, Controller, Delete, Get, Headers, Injectable, NotFoundException, Param, ParseUUIDPipe, Patch, Post, Put, Query } from '@nestjs/common';
import { IsIn, IsOptional, IsString, Matches, MaxLength } from 'class-validator';
import { DataSource } from 'typeorm';
import { WalletAuth } from '../auth/wallet';
import { PanelsService } from '../panels.service';

class ProfileEdit {
  @IsString() @Matches(/\S/) @MaxLength(60) name!: string;
  @IsString() @MaxLength(300) bio!: string;
}
class CommentInput {
  @IsString() @Matches(/\S/) @MaxLength(1500) body!: string;
}
class Browse {
  @IsOptional() @IsString() @MaxLength(100) q?: string;
  @IsOptional() @IsIn(['all','following','saved']) scope?: string;
  @IsOptional() @Matches(/^\d{1,6}$/) offset?: string;
}
@Injectable()
export class SocialService {
  constructor(readonly db: DataSource) {}
  cards(actor: string | null, filter: Browse, author: string | null = null) {
    return this.db.query(`SELECT d.id,d.title,d.spec,d."publishedAt",d."originalId",
      json_build_object(
        'id', p.id,
        'name', p.name,
        'wallet', CASE WHEN p.wallet ~ '^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$' THEN p.wallet ELSE NULL END,
        'verified', (p.is_guest = false AND p.wallet ~ '^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$'),
        'isFollowing', EXISTS(SELECT FROM following WHERE actor=$1 AND target=p.id)
      ) AS author,
      (SELECT count(*)::int FROM reaction WHERE panel=d.id AND kind='like') AS "likeCount",
      (SELECT count(*)::int FROM panel_comment WHERE panel=d.id) AS "commentCount",
      EXISTS(SELECT FROM reaction WHERE panel=d.id AND actor=$1 AND kind='like') AS liked,
      EXISTS(SELECT FROM reaction WHERE panel=d.id AND actor=$1 AND kind='save') AS saved
      FROM dashboard d LEFT JOIN profile p ON p.id::text=d."ownerHash"
      WHERE d."publishedAt" IS NOT NULL AND ($2::text IS NULL OR d."ownerHash"=$2)
      AND (d.title ILIKE $3 OR p.name ILIKE $3)
      AND ($4 <> 'following' OR EXISTS(SELECT FROM following WHERE actor=$1 AND target=p.id))
      AND ($4 <> 'saved' OR EXISTS(SELECT FROM reaction WHERE actor=$1 AND panel=d.id AND kind='save'))
      ORDER BY d."publishedAt" DESC,d.id LIMIT 30 OFFSET $5`,
      [actor,author,'%'+(filter.q || '')+'%',filter.scope || 'all',Number(filter.offset || 0)]);
  }
  async profile(id: string, actor: string | null = null) {
    const [profile] = await this.db.query(`SELECT p.id, CASE WHEN p.wallet ~ '^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$' THEN p.wallet ELSE NULL END AS wallet, p.name, p.bio, p.is_guest AS "isGuest",
      (p.is_guest = false AND p.wallet ~ '^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$') AS verified,
      (SELECT count(*)::int FROM dashboard WHERE "ownerHash"=p.id::text AND "publishedAt" IS NOT NULL) AS "postCount",
      (SELECT count(*)::int FROM following WHERE target=p.id) AS followers,
      (SELECT count(*)::int FROM following WHERE actor=p.id) AS following,
      EXISTS(SELECT FROM following WHERE actor=$2 AND target=p.id) AS "isFollowing"
      FROM profile p WHERE id=$1`,[id, actor]);
    if (!profile) throw new NotFoundException();
    return profile;
  }
}
@Controller()
export class SocialController {
  constructor(private readonly social: SocialService, private readonly auth: WalletAuth, private readonly panels: PanelsService) {}
  @Get('feed') async feed(@Query() query: Browse,@Headers('authorization') header?: string) {
    const actor = (query.scope && query.scope !== 'all')
      ? await this.auth.owner(header)
      : await this.auth.optionalOwner(header);
    return this.social.cards(actor,query);
  }
  @Get('me') async me(@Headers('authorization') header?: string) { return this.social.profile(await this.auth.owner(header)); }
  @Patch('me') async edit(@Body() data: ProfileEdit,@Headers('authorization') header?: string) {
    const id=await this.auth.owner(header);
    await this.social.db.query('UPDATE profile SET name=$2,bio=$3 WHERE id=$1',[id,data.name,data.bio]);
    return this.social.profile(id);
  }
  @Get('profiles/:id') async profile(@Param('id',ParseUUIDPipe) id:string,@Headers('authorization') header?: string) {
    const actor = await this.auth.optionalOwner(header);
    return this.social.profile(id, actor);
  }
  @Get('profiles/:id/posts') async posts(@Param('id',ParseUUIDPipe) id:string,@Query() query: Browse,@Headers('authorization') header?: string) {
    const actor = await this.auth.optionalOwner(header);
    return this.social.cards(actor,query,id);
  }
  @Put('profiles/:id/follow') async follow(@Param('id',ParseUUIDPipe) id:string,@Headers('authorization') h:string) {
    const actor=await this.auth.owner(h);
    if(actor===id) throw new BadRequestException();
    await this.social.profile(id);
    await this.social.db.query('INSERT INTO following VALUES ($1,$2) ON CONFLICT DO NOTHING',[actor,id]);
  }
  @Delete('profiles/:id/follow') async unfollow(@Param('id',ParseUUIDPipe) id:string,@Headers('authorization') h:string) {
    await this.social.db.query('DELETE FROM following WHERE actor=$1 AND target=$2',[await this.auth.owner(h),id]);
  }
  @Put('dashboards/:id/actions/:kind') async react(@Param('id',ParseUUIDPipe) id:string,@Param('kind') kind:string,@Headers('authorization') h:string) {
    if (!['like','save'].includes(kind)) throw new BadRequestException();
    const actor=await this.auth.owner(h);
    await this.panels.read(id);
    await this.social.db.query('INSERT INTO reaction VALUES ($1,$2,$3) ON CONFLICT DO NOTHING',[id,actor,kind]);
  }
  @Delete('dashboards/:id/actions/:kind') async undo(@Param('id',ParseUUIDPipe) id:string,@Param('kind') kind:string,@Headers('authorization') h:string) {
    await this.social.db.query('DELETE FROM reaction WHERE panel=$1 AND actor=$2 AND kind=$3',[id,await this.auth.owner(h),kind]);
  }
  @Get('dashboards/:id/comments') async comments(@Param('id',ParseUUIDPipe) id:string,@Query() query: Browse) {
    await this.panels.read(id);
    return this.social.db.query('SELECT c.*,p.name,(p.is_guest = false AND p.wallet ~ \'^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$\') AS verified FROM panel_comment c JOIN profile p ON p.id=c.actor WHERE panel=$1 ORDER BY created DESC,c.id LIMIT 30 OFFSET $2',[id,Number(query.offset || 0)]);
  }
  @Post('dashboards/:id/comments') async comment(@Param('id',ParseUUIDPipe) id:string,@Body() input:CommentInput,@Headers('authorization') h:string) {
    const actor=await this.auth.owner(h);
    await this.panels.read(id);
    const [inserted]=await this.social.db.query('INSERT INTO panel_comment(panel,actor,body) VALUES ($1,$2,$3) RETURNING id',[id,actor,input.body]);
    const [comment]=await this.social.db.query('SELECT c.*,p.name,(p.is_guest = false AND p.wallet ~ \'^([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})$\') AS verified FROM panel_comment c JOIN profile p ON p.id=c.actor WHERE c.id=$1',[inserted.id]);
    return comment;
  }
}
