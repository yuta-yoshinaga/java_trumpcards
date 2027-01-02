(function ($) {
    'use strict';

    var themes = [
        'Cerulean', 'Cosmo', 'Cyborg', 'Darkly', 'Flatly', 'Journal', 'Litera',
        'Lumen', 'Materia', 'Sandstone', 'Simplex', 'Slate', 'Solar',
        'Spacelab', 'Superhero', 'United', 'Yeti'
    ];
    var themeKey = 'java_trumpcards.theme';
    var currentTheme = 'Darkly';
    var busy = false;
    var previousChips = null;

    function validTheme(value) {
        var legacyThemes = { Paper: 'Materia', Readable: 'Litera' };
        value = legacyThemes[value] || value;
        return themes.indexOf(value) !== -1 ? value : 'Darkly';
    }

    function setTheme(theme) {
        currentTheme = validTheme(theme);
        var href = $('#theme-css').attr('href');
        var themedHref = href.replace(/\/[^/]+\/bootstrap\.min\.css$/,
            '/' + currentTheme.toLowerCase() + '/bootstrap.min.css');
        $('#theme-css').attr('href', themedHref);
    }

    function setBusy(value) {
        busy = value;
        $('main').attr('aria-busy', value ? 'true' : 'false');
        $('main button, .bet_form input').prop('disabled', value);
    }

    function cardImage(card, hidden) {
        var suits = {
            SPADE: 'スペード', CLOVER: 'クローバー', HEART: 'ハート', DIAMOND: 'ダイヤ'
        };
        var letters = { SPADE: 's', CLOVER: 'c', HEART: 'h', DIAMOND: 'd' };
        var value = Number(card.value);
        var design = card.design;
        var alt = hidden ? '裏向きのカード' : suits[design] + 'の' + value;
        var image = $('<img>').addClass('img-fluid').attr('alt', alt);
        image.attr('src', hidden ? './images/z01.png' : './images/' + letters[design] + ('0' + value).slice(-2) + '.png');
        return image;
    }

    function renderHand(title, hand, index, count, dealer, hideDealerCard, phase, current) {
        var section = $('<section>').addClass('hand');
        var heading = $('<div>').addClass('hand-heading');
        var label = title + '手札' + (dealer || count === 1 ? '' : ' ' + index);
        heading.append($('<h3>').addClass('hand-title').text(label));
        if (!(dealer && phase !== 5)) heading.append($('<h3>').addClass('hand-title').text('スコア ' + hand.score));
        if (!dealer) heading.append($('<span>').addClass('hand-bet').text('ベット ' + hand.bet));
        if (current) section.attr('aria-current', 'true');
        section.append(heading);
        var cards = $('<div>').addClass('cards');
        (hand.cards || []).forEach(function (card, at) {
            cards.append($('<div>').addClass('card-slot').append(cardImage(card, hideDealerCard && at > 0)));
        });
        if (hideDealerCard && (hand.cards || []).length > 0) {
            cards.append($('<div>').addClass('card-slot').append(cardImage({}, true)));
        }
        section.append(cards);
        if (!dealer && phase === 5) {
            var result = hand.surrendered ? 'サレンダー' : hand.busted ? 'バースト'
                : hand.result === 1 ? '勝ち' : hand.result === 0 ? '引き分け' : '負け';
            var change = Number(hand.netChange);
            var amount = change > 0 ? '+' + change : change < 0 ? '−' + Math.abs(change) : '±0';
            section.append($('<div>').addClass('hand-result').text(result + ' ' + amount));
        }
        return section;
    }

    function showMessage(reply, oldChips) {
        var game = reply.game;
        if (reply.gameLost) return '前の対局が見つからないため、新しく始めました。';
        if (game.message && !game.messageCode) {
            if (game.message.indexOf('chips') !== -1 || game.message.indexOf('Chips') !== -1) return 'チップが足りません。';
            if (game.message === 'Invalid bet amount.') return 'ベット額は 10 から 10000 までの 10 の倍数にしてください。';
            if (game.message === 'deck exhausted') return '山札が足りません。ほかの操作を選んでください。';
            if (game.message === 'Maximum number of hands reached.') return 'これ以上スプリットできません。';
            return 'その操作はできません。';
        }
        if (oldChips !== null && game.player.chips > oldChips && game.phase === 1) return 'チップが足りなくなったため、補充しました。';
        if (game.phase === 1) return 'ベット額を決めて、ベットしてください。';
        if (game.phase === 3) return 'ディーラーのブラックジャックに備えますか？';
        if (game.phase === 5) {
            var messages = { 1: 'あなたの勝ちです。', 0: '引き分けです。', '-1': 'あなたの負けです。' };
            return game.hands.length === 1 ? (messages[String(game.hands[0].result)] || '') : 'ラウンド終了です。';
        }
        return '';
    }

    function render(reply, oldChips) {
        var game = reply.game;
        var phase = Number(game.phase);
        var field = $('.trumpcards_field').empty();
        $('.chips').text('チップ ' + game.player.chips);
        if (Number(game.insuranceBet) > 0) field.append($('<div>').addClass('insurance').text('インシュランス ' + game.insuranceBet));
        if (phase !== 1) {
            field.append(renderHand('ディーラー', game.dealer, 0, 1, true, phase !== 5, phase, false));
            game.hands.forEach(function (hand, at) {
                var current = phase === 4 && at === game.currentHandIdx;
                field.append(renderHand('プレイヤー', hand, at + 1, game.hands.length, false, false, phase, current));
            });
        }
        $('.bet_form').prop('hidden', phase !== 1);
        $('.btn_field [data-func]').each(function () {
            var func = $(this).data('func');
            var insurance = phase === 3 && (func === 'insurance' || func === 'declineinsurance');
            var action = phase === 4 && ['hit', 'stand', 'doubledown', 'split', 'surrender'].indexOf(func) !== -1;
            var visible = insurance || action || (phase === 5 && func === 'reset');
            $(this).prop('hidden', !visible).prop('disabled', false);
            if (func === 'doubledown') $(this).prop('disabled', game.doubleDownBlock !== 0);
            if (func === 'split' || func === 'surrender') {
                var hand = game.hands[game.currentHandIdx] || {};
                $(this).prop('disabled', func === 'split' ? !hand.canSplit : !hand.canSurrender);
            }
        });
        $('#message').text(showMessage(reply, oldChips));
    }

    function requestGame(func, amount) {
        if (busy) return;
        var oldChips = previousChips;
        var active = document.activeElement;
        var activeControl = active && $(active).is('button, input, select, textarea')
            && $(active).closest('main').length > 0;

        function restoreFocus() {
            if (!activeControl) return;
            var target = $(active);
            if (target.is(':visible') && !target.prop('disabled')) target.trigger('focus');
            else $('main button:visible:not(:disabled)').first().trigger('focus');
        }

        setBusy(true);
        $.ajax({
            url: './FrontController',
            method: 'POST',
            data: amount === undefined ? { func: func } : { func: func, amount: amount },
            dataType: 'json',
            timeout: 15000
        })
            .done(function (reply) {
                setBusy(false);
                render(reply, oldChips);
                previousChips = reply.game.player.chips;
                restoreFocus();
            }).fail(function () {
                setBusy(false);
                // The server may have carried the command out, so read the state before the next one.
                $('.btn_field [data-func], .bet_form').prop('hidden', true);
                $('.btn_field [data-func="state"]').prop('hidden', false);
                $('#message').text('通信に失敗しました。もう一度お試しください。');
                restoreFocus();
            });
    }

    function selectTheme(theme) { $('#theme input[value="' + validTheme(theme) + '"]').prop('checked', true); }

    $(function () {
        try {
            setTheme(window.localStorage.getItem(themeKey));
        } catch (ignore) {
            setTheme('Darkly');
        }
        $('.btn_field').on('click', '[data-func]', function () { requestGame($(this).data('func')); });
        $('.bet_form').on('submit', function (event) {
            event.preventDefault();
            var raw = $('#bet-amount').val();
            if (!/^\d{1,9}$/.test(raw)) { $('#message').text('ベット額は 10 から 10000 までの 10 の倍数にしてください。'); return; }
            requestGame('bet', raw);
        });
        $('#appMenuModal').on('show.bs.modal', function () {
            selectTheme(currentTheme);
        }).on('click', '.default-theme', function () {
            selectTheme('Darkly');
        }).on('click', '.apply-theme', function () {
            var selected = $('#theme input:checked').val();
            setTheme(selected);
            try {
                window.localStorage.setItem(themeKey, currentTheme);
            } catch (ignore) {
                // Theme still applies for this page when storage is unavailable.
            }
        });
        requestGame('state');
    });
}(jQuery));
