(function ($) {
    'use strict';

    var themes = [
        'Cerulean', 'Cosmo', 'Cyborg', 'Darkly', 'Flatly', 'Journal', 'Litera',
        'Lumen', 'Materia', 'Sandstone', 'Simplex', 'Slate', 'Solar',
        'Spacelab', 'Superhero', 'United', 'Yeti'
    ];
    var themeKey = 'java_trumpcards.theme';
    var currentTheme = 'Darkly';
    var canPlay = false;
    var gameEnd = false;

    function validTheme(value) {
        var legacyThemes = { Paper: 'Materia', Readable: 'Litera' };
        value = legacyThemes[value] || value;
        return themes.indexOf(value) !== -1 ? value : 'Darkly';
    }

    function setTheme(theme) {
        currentTheme = validTheme(theme);
        $('#theme-css').attr('href', $('#theme-css').attr('href').replace(/\/[^/]+\/bootstrap\.min\.css$/, '/' + currentTheme.toLowerCase() + '/bootstrap.min.css'));
    }

    function setButtons(busy) {
        $('.btn_field button').prop('disabled', busy);
        if (!busy) {
            $('.reset').prop('disabled', false);
            $('.hit, .stand').prop('disabled', !canPlay || gameEnd);
        }
    }

    function cardImage(card, hidden) {
        var suits = { 1: 'スペード', 2: 'クローバー', 3: 'ハート', 4: 'ダイヤ' };
        var letters = { 1: 's', 2: 'c', 3: 'h', 4: 'd' };
        var value = Number(card.value);
        var type = Number(card.type);
        var image = $('<img>').addClass('img-fluid').attr('alt', hidden ? '裏向きのカード' : suits[type] + 'の' + value);
        if (hidden) {
            image.attr('src', './images/z01.png');
        } else {
            image.attr('src', './images/' + letters[type] + ('0' + value).slice(-2) + '.png');
        }
        return image;
    }

    function renderHand(title, hand, hideDealerCard) {
        var section = $('<section>').addClass('hand');
        var heading = $('<div>').addClass('hand-heading');
        heading.append($('<h3>').addClass('hand-title').text(title + '手札'));
        heading.append($('<h3>').addClass('hand-title').text('スコア ' + (hand.score === null ? '' : hand.score)));
        section.append(heading);

        var cards = $('<div>').addClass('cards');
        hand.cards.forEach(function (card, index) {
            var hidden = hideDealerCard && index > 0;
            cards.append($('<div>').addClass('card-slot').append(cardImage(card, hidden)));
        });
        if (hideDealerCard) {
            cards.append($('<div>').addClass('card-slot').append(cardImage({}, true)));
        }
        section.append(cards);
        return section;
    }

    function renderState(state) {
        gameEnd = state.gameEnd === true;
        canPlay = true;
        var field = $('.trumpcards_field').empty();
        field.append(renderHand('ディーラー', state.dealer, !gameEnd));
        field.append(renderHand('プレイヤー', state.player, false));

        if (gameEnd) {
            var messages = { 1: 'あなたの勝ちです。', 0: '引き分けです。', '-1': 'あなたの負けです。' };
            $('#message').text(messages[String(state.result)] || '');
        } else {
            $('#message').text('');
        }
        setButtons(false);
    }

    function requestGame(func) {
        var previousCanPlay = canPlay;
        var previousGameEnd = gameEnd;
        setButtons(true);
        $.ajax({
            url: './FrontController',
            method: 'POST',
            data: { func: func },
            dataType: 'json',
            timeout: 15000
        }).done(function (state) {
            renderState(state);
            if ((func === 'hit' || func === 'stand') && state.newGame === true) {
                $('#message').text('前の対局が見つからないため、配り直しました。');
            }
        }).fail(function () {
            canPlay = previousCanPlay;
            gameEnd = previousGameEnd;
            $('#message').text('通信に失敗しました。もう一度お試しください。');
            setButtons(false);
        });
    }

    function selectTheme(theme) {
        var selected = validTheme(theme);
        var input = $('#theme input[value="' + selected + '"]');
        input.prop('checked', true);
    }

    $(function () {
        try {
            setTheme(window.localStorage.getItem(themeKey));
        } catch (ignore) {
            setTheme('Darkly');
        }

        $('.btn_field').on('click', '.reset', function () { requestGame('reset'); });
        $('.btn_field').on('click', '.hit', function () { requestGame('hit'); });
        $('.btn_field').on('click', '.stand', function () { requestGame('stand'); });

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

        setButtons(true);
        requestGame('state');
    });
}(jQuery));
