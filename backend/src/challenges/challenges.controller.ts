import { Body, Controller, Get, Headers, Param, ParseUUIDPipe, Post, Put, Query } from '@nestjs/common';
import { WalletAuth } from '../auth/wallet';
import {
  ChallengeBrowse, ChallengeCheckin, ChallengeLeaderboard, ChallengePage,
  CreateChallenge, JoinChallenge, RefreshValuation, TrackHoldings,
} from './challenge.dto';
import { ChallengesService } from './challenges.service';

@Controller('challenges')
export class ChallengesController {
  constructor(private readonly challenges: ChallengesService, private readonly auth: WalletAuth) {}

  @Post()
  async create(@Body() input: CreateChallenge, @Headers('authorization') header?: string) {
    return this.challenges.create(input, await this.auth.owner(header));
  }

  @Get()
  async browse(@Query() query: ChallengeBrowse, @Headers('authorization') header?: string) {
    const actor = header || query.scope === 'mine' ? await this.auth.owner(header) : null;
    return this.challenges.browse(query, actor);
  }

  @Get(':id')
  read(@Param('id', ParseUUIDPipe) id: string) { return this.challenges.read(id); }

  @Put(':id/participation')
  async join(@Param('id', ParseUUIDPipe) id: string, @Body() input: JoinChallenge,
    @Headers('authorization') header?: string) {
    return this.challenges.join(id, await this.auth.owner(header), input);
  }

  @Get(':id/participation')
  async me(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') header?: string) {
    return this.challenges.me(id, await this.auth.owner(header));
  }

  @Post(':id/checkins')
  async checkin(@Param('id', ParseUUIDPipe) id: string, @Body() input: ChallengeCheckin,
    @Headers('authorization') header?: string) {
    return this.challenges.checkin(id, await this.auth.owner(header), input);
  }

  @Get(':id/leaderboard')
  leaderboard(@Param('id', ParseUUIDPipe) id: string, @Query() query: ChallengeLeaderboard) {
    return this.challenges.leaderboard(id, query);
  }

  @Put(':id/holdings')
  async track(@Param('id', ParseUUIDPipe) id: string, @Body() input: TrackHoldings,
    @Headers('authorization') header?: string) {
    return this.challenges.track(id, await this.auth.owner(header), input);
  }

  @Post(':id/valuation')
  async refresh(@Param('id', ParseUUIDPipe) id: string, @Body() input: RefreshValuation,
    @Headers('authorization') header?: string) {
    return this.challenges.refresh(id, await this.auth.owner(header), input);
  }

  @Get(':id/participants/:participantId/checkins')
  history(@Param('id', ParseUUIDPipe) id: string,
    @Param('participantId', ParseUUIDPipe) participantId: string, @Query() query: ChallengePage) {
    return this.challenges.history(id, participantId, query);
  }

  @Put(':id/close')
  async close(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') header?: string) {
    return this.challenges.close(id, await this.auth.owner(header));
  }
}
